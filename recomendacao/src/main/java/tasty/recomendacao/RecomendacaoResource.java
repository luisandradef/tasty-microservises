package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Tag(name = "Recomendações", description = "Filmes e séries sugeridos a partir do perfil musical do usuário do token.")
@Path("/recomendacoes")
@RolesAllowed({"USER", "ADMIN"})
public class RecomendacaoResource {
    /** Candidatos: discover do TMDB com os gêneros mais fortes do usuário (ver Tmdb.descobrir). */
    static final int GENEROS_NO_DISCOVER = 3;
    static final int POR_LISTA = 10;
    static final String AVISO_POPULARES = "Perfil musical indisponível no momento: estes são títulos populares, não personalizados";

    /** aviso: preenchido quando a resposta não é personalizada (fallback de títulos populares). */
    public record Resposta(List<Recomendacao> filmes, List<Recomendacao> series, String aviso) {}

    @Inject
    JsonWebToken jwt;

    @Inject
    PerfilRemoto perfil;

    @Inject
    Tmdb tmdb;

    @Operation(summary = "Gera recomendações de filmes e séries para o usuário do token", description = "Até 10 filmes e 10 séries, cada lista com score de 0 a 100. Se o perfil-musical estiver fora do ar, devolve títulos populares.")
    @POST
    @Path("/gerar")
    public Resposta gerar() {
        long usuarioId = Acesso.usuario(jwt);
        Optional<PerfilClient.Perfil> p = perfil.perfil(usuarioId); // o JWT do usuário vai junto (propagateHeaders)
        if (p.isEmpty()) {
            return populares(usuarioId);
        }
        Afinidade afinidade = QuarkusTransaction.requiringNew().call(() ->
                new Afinidade(p.get(), Harmonizacao.listAll(), Avaliacao.list("usuarioId", usuarioId)));
        if (afinidade.pesoTmdb.isEmpty()) {
            throw new BadRequestException("Adicione gêneros ou artistas ao seu perfil antes de gerar recomendações");
        }
        List<String> preferidos = afinidade.generosPreferidos();
        List<Titulo> filmes = tmdb.descobrir(Titulo.Tipo.FILME, generosDoDiscover(Titulo.Tipo.FILME, preferidos));
        List<Titulo> series = tmdb.descobrir(Titulo.Tipo.SERIE, generosDoDiscover(Titulo.Tipo.SERIE, preferidos));
        return QuarkusTransaction.requiringNew().call(() -> {
            Set<Long> jaVistos = jaVistos(usuarioId);
            return new Resposta(
                    recomendar(usuarioId, afinidade, filmes, jaVistos),
                    recomendar(usuarioId, afinidade, series, jaVistos),
                    null);
        });
    }

    @Operation(summary = "Histórico de recomendações de um usuário, do maior para o menor score")
    @GET
    @Path("/{usuario}")
    public List<Recomendacao> historico(@PathParam("usuario") long usuario) {
        Acesso.exigirDonoOuAdmin(jwt, usuario);
        return Recomendacao.list("usuarioId", Sort.descending("score", "geradaEm"), usuario);
    }

    /** Os 3 gêneros mais fortes que existem nesse tipo (série não tem Terror, Romance...). */
    static List<String> generosDoDiscover(Titulo.Tipo tipo, List<String> preferidos) {
        return preferidos.stream()
                .filter(g -> !GenerosTmdb.ids(tipo, List.of(g)).isEmpty())
                .limit(GENEROS_NO_DISCOVER)
                .toList();
    }

    /**
     * Fallback do perfil-musical indisponível: títulos populares do TMDB (ou do cache, se o TMDB também falhar),
     * sem score de afinidade. Não entram no histórico, porque não foram calculados para o usuário.
     */
    Resposta populares(long usuarioId) {
        List<Titulo> filmes = tmdb.descobrir(Titulo.Tipo.FILME, List.of());
        List<Titulo> series = tmdb.descobrir(Titulo.Tipo.SERIE, List.of());
        Set<Long> jaVistos = QuarkusTransaction.requiringNew().call(() -> jaVistos(usuarioId));
        return new Resposta(popularesDe(usuarioId, filmes, jaVistos), popularesDe(usuarioId, series, jaVistos), AVISO_POPULARES);
    }

    static List<Recomendacao> popularesDe(long usuarioId, List<Titulo> titulos, Set<Long> jaVistos) {
        return titulos.stream().filter(t -> !jaVistos.contains(t.id)).limit(POR_LISTA).map(t -> {
            Recomendacao r = new Recomendacao();
            r.usuarioId = usuarioId;
            r.titulo = t;
            r.score = 0;
            r.nivel = Recomendacao.Nivel.EXPLORAR;
            r.justificativa = "Título popular no momento";
            return r;
        }).toList();
    }

    /** Título já avaliado ou na lista "quero assistir" não é sugerido de novo. */
    static Set<Long> jaVistos(long usuarioId) {
        return Stream.concat(
                        Avaliacao.<Avaliacao>stream("usuarioId", usuarioId).map(a -> a.titulo.id),
                        ItemListaAssistir.<ItemListaAssistir>stream("usuarioId", usuarioId).map(i -> i.titulo.id))
                .collect(Collectors.toSet());
    }

    static List<Recomendacao> recomendar(long usuarioId, Afinidade afinidade, List<Titulo> titulos, Set<Long> jaVistos) {
        List<Titulo> candidatos = titulos.stream().filter(t -> !jaVistos.contains(t.id)).toList();
        return afinidade.ranquear(candidatos).stream().limit(POR_LISTA).map(p -> {
            Recomendacao r = new Recomendacao();
            r.usuarioId = usuarioId;
            r.titulo = p.titulo();
            r.score = p.score();
            r.nivel = p.nivel();
            r.justificativa = p.justificativa();
            r.persist();
            return r;
        }).toList();
    }
}
