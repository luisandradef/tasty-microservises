package tasty.perfil;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.util.List;

@ApplicationScoped
public class MusicBrainz {
    /**
     * mbid null = artista não encontrado ou MusicBrainz indisponível; falhou = indisponível (vale tentar de novo depois,
     * ver Reenriquecimento). generos = nomes do MusicBrainz já filtrados.
     */
    public record Resultado(String mbid, String nomeEncontrado, List<String> generos, boolean falhou) {}

    private static final Logger LOG = Logger.getLogger(MusicBrainz.class);
    private static final Resultado NAO_ENCONTRADO = new Resultado(null, null, List.of(), false);
    private static final Resultado FALHOU = new Resultado(null, null, List.of(), true);

    @Inject
    @RestClient
    MusicBrainzClient client;

    /** Nunca lança: se o MusicBrainz falhar (já com @Timeout e @Retry no client), o artista é salvo sem gêneros. */
    @Fallback(fallbackMethod = "semGeneros")
    public Resultado buscarGeneros(String nome) {
        List<MusicBrainzClient.Artista> achados = client.buscar(nome, 1).artists();
        if (achados == null || achados.isEmpty()) {
            return NAO_ENCONTRADO;
        }
        MusicBrainzClient.Artista a = client.artista(achados.get(0).id(), "genres tags");
        // sem gêneros curados, as tags da comunidade passam pela mesma tabela e pelo mesmo corte
        List<MusicBrainzClient.Voto> votos = a.genres() == null || a.genres().isEmpty() ? a.tags() : a.genres();
        return new Resultado(a.id(), a.name(), principais(votos, brasileiro(a)), false);
    }

    Resultado semGeneros(String nome, Throwable erro) {
        LOG.warnf("MusicBrainz falhou para '%s': %s", nome, erro.toString());
        return FALHOU;
    }

    /**
     * Nomes com pelo menos 25% dos votos do mais votado (corte relativo: artistas brasileiros costumam ter 1 voto por gênero).
     * "funk" de artista brasileiro é o funk carioca; de outros países, o funk americano.
     */
    static List<String> principais(List<MusicBrainzClient.Voto> votos, boolean brasileiro) {
        if (votos == null) {
            return List.of();
        }
        int max = votos.stream().mapToInt(MusicBrainz::contagem).max().orElse(0);
        return votos.stream()
                .filter(v -> v.name() != null && contagem(v) > 0 && contagem(v) * 4 >= max)
                .map(v -> v.name().toLowerCase())
                .map(n -> brasileiro && n.equals("funk") ? "funk carioca" : n)
                .distinct()
                .toList();
    }

    static boolean brasileiro(MusicBrainzClient.Artista a) {
        return "BR".equals(a.country())
                || (a.area() != null && a.area().paises() != null && a.area().paises().contains("BR"));
    }

    private static int contagem(MusicBrainzClient.Voto v) {
        return v.count() == null ? 0 : v.count();
    }
}
