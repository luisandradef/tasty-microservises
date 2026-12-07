package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.ServiceUnavailableException;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Chamadas ao TMDB com tolerância a falhas. Cada método tem seu próprio circuito: após 4 tentativas com
 * metade falhando, o circuito abre por 30 s e o fallback (cache local de Titulo) responde sem chamar o TMDB.
 * "Não encontrado" (404) não é falha do TMDB: não repete, não abre o circuito e não cai no fallback.
 * O timeout (4 s) fica abaixo do read-timeout do client (5 s) para ser ele quem corta uma resposta lenta.
 */
@ApplicationScoped
@Timeout(4000)
@Retry(maxRetries = 1, delay = 500, abortOn = NotFoundException.class)
@CircuitBreaker(requestVolumeThreshold = 4, failureRatio = 0.5, delay = 30000, skipOn = NotFoundException.class)
public class Tmdb {
    static final int VOTOS_MINIMOS = 200;
    static final int PAGINAS = 3;
    /** No fallback de descobrir: o mesmo tanto que 3 páginas do TMDB. */
    static final int LIMITE_CACHE = 60;

    private static final Logger LOG = Logger.getLogger(Tmdb.class);

    @Inject
    @RestClient
    TmdbClient client;

    /** Busca filmes e séries (pessoas são ignoradas) e grava/atualiza o cache. */
    @Fallback(fallbackMethod = "buscarNoCache", skipOn = NotFoundException.class)
    public List<Titulo> buscar(String busca) {
        List<TmdbClient.Item> itens = Objects.requireNonNullElse(client.buscar(busca).results(), List.of());
        return QuarkusTransaction.requiringNew().call(() -> itens.stream()
                .map(i -> switch (Objects.requireNonNullElse(i.mediaType(), "")) {
                    case "movie" -> TituloResource.gravar(Titulo.Tipo.FILME, i);
                    case "tv" -> TituloResource.gravar(Titulo.Tipo.SERIE, i);
                    default -> null;
                })
                .filter(Objects::nonNull)
                .toList());
    }

    List<Titulo> buscarNoCache(String busca) {
        LOG.warnf("TMDB indisponível na busca '%s': usando o cache local", busca);
        return Titulo.list("lower(nome) like ?1", Sort.by("nome"), "%" + busca.toLowerCase(Locale.ROOT) + "%");
    }

    /** Detalhe de um título que ainda não está no cache (quem chama já conferiu o cache). */
    @Fallback(fallbackMethod = "detalheIndisponivel", skipOn = NotFoundException.class)
    public Titulo detalhe(Titulo.Tipo tipo, int tmdbId) {
        TmdbClient.Item i = tipo == Titulo.Tipo.FILME ? client.filme(tmdbId) : client.serie(tmdbId);
        return QuarkusTransaction.requiringNew().call(() -> TituloResource.gravar(tipo, i));
    }

    Titulo detalheIndisponivel(Titulo.Tipo tipo, int tmdbId) {
        LOG.warnf("TMDB indisponível no detalhe %s %d, que não está no cache", tipo, tmdbId);
        throw new ServiceUnavailableException("TMDB indisponível e título fora do cache local");
    }

    /**
     * Candidatos do discover (3 páginas, no mínimo 200 votos, por popularidade) com estes gêneros canônicos;
     * sem gêneros = títulos populares. Grava/atualiza o cache e não repete títulos.
     */
    @Fallback(fallbackMethod = "descobrirNoCache")
    public List<Titulo> descobrir(Titulo.Tipo tipo, List<String> generos) {
        String ids = generos.isEmpty() ? null // parâmetro omitido: sem filtro de gênero
                : GenerosTmdb.ids(tipo, generos).stream().map(String::valueOf).collect(Collectors.joining("|"));
        List<TmdbClient.Item> itens = new ArrayList<>();
        for (int pagina = 1; pagina <= PAGINAS; pagina++) {
            TmdbClient.Pagina pg = tipo == Titulo.Tipo.FILME
                    ? client.descobrirFilmes(ids, VOTOS_MINIMOS, pagina)
                    : client.descobrirSeries(ids, VOTOS_MINIMOS, pagina);
            itens.addAll(Objects.requireNonNullElse(pg.results(), List.of()));
        }
        return QuarkusTransaction.requiringNew().call(() -> {
            Map<Long, Titulo> titulos = new LinkedHashMap<>(); // as páginas podem repetir títulos
            itens.forEach(i -> {
                Titulo t = TituloResource.gravar(tipo, i);
                titulos.put(t.id, t);
            });
            return List.copyOf(titulos.values());
        });
    }

    /** Fallback: títulos do cache desse tipo com algum dos gêneros, os de maior nota primeiro. */
    List<Titulo> descobrirNoCache(Titulo.Tipo tipo, List<String> generos) {
        LOG.warnf("TMDB indisponível no discover de %s %s: usando o cache local", tipo, generos);
        return Titulo.<Titulo>list("tipo", Sort.descending("notaMedia"), tipo).stream()
                .filter(t -> generos.isEmpty() || generos.stream().anyMatch(t.generos::containsKey))
                .limit(LIMITE_CACHE)
                .toList();
    }
}
