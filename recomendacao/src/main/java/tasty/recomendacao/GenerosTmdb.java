package tasty.recomendacao;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Única tabela de gêneros do TMDB. O nome canônico é o do gênero de FILME (o mesmo do harmonizacao.csv);
 * os gêneros de série são convertidos para os de filme equivalentes, assim todo o resto do sistema
 * (harmonização, score, justificativa) trabalha com um só conjunto de gêneros.
 */
public final class GenerosTmdb {
    /** idsTv: gêneros de série do TMDB que equivalem a este gênero de filme. */
    record Genero(int idFilme, String nome, List<Integer> idsTv) {}

    static final List<Genero> TODOS = List.of(
            new Genero(28, "Ação", List.of(10759)),               // TV Action & Adventure
            new Genero(12, "Aventura", List.of(10759)),           // TV Action & Adventure
            new Genero(16, "Animação", List.of(16)),
            new Genero(35, "Comédia", List.of(35)),
            new Genero(80, "Crime", List.of(80)),
            new Genero(99, "Documentário", List.of(99)),
            new Genero(18, "Drama", List.of(18)),
            new Genero(10751, "Família", List.of(10751, 10762)),  // TV Family, Kids
            new Genero(14, "Fantasia", List.of(10765)),           // TV Sci-Fi & Fantasy
            new Genero(878, "Ficção científica", List.of(10765)), // TV Sci-Fi & Fantasy
            new Genero(10752, "Guerra", List.of(10768)),          // TV War & Politics
            new Genero(37, "Faroeste", List.of(37)),
            new Genero(9648, "Mistério", List.of(9648)),
            // sem gênero de série equivalente no TMDB (TV News, Reality, Soap e Talk também não têm par)
            new Genero(36, "História", List.of()),
            new Genero(10402, "Música", List.of()),
            new Genero(10749, "Romance", List.of()),
            new Genero(27, "Terror", List.of()),
            new Genero(53, "Thriller", List.of()),
            new Genero(10770, "Cinema TV", List.of()));

    private GenerosTmdb() {}

    /**
     * Gêneros canônicos de um título com o peso de cada um: 1,0; numa série, um gênero de TV que vira N gêneros
     * de filme conta 1/N para cada (Sci-Fi & Fantasy → 0,5 Ficção científica + 0,5 Fantasia). Ids sem par são ignorados.
     */
    static Map<String, Double> generos(Titulo.Tipo tipo, Collection<Integer> idsTmdb) {
        Map<String, Double> generos = new TreeMap<>();
        for (Genero g : TODOS) {
            if (tipo == Titulo.Tipo.FILME) {
                if (idsTmdb.contains(g.idFilme())) {
                    generos.put(g.nome(), 1.0);
                }
                continue;
            }
            for (int idTv : g.idsTv()) {
                if (idsTmdb.contains(idTv)) {
                    long divididoEm = TODOS.stream().filter(o -> o.idsTv().contains(idTv)).count();
                    generos.merge(g.nome(), 1.0 / divididoEm, Math::max); // Family + Kids: Família continua 1,0
                }
            }
        }
        return generos;
    }

    static boolean existe(String nome) {
        return TODOS.stream().anyMatch(g -> g.nome().equals(nome));
    }

    /** Ids do TMDB (de filme ou de série) para usar no discover; gêneros sem par em série ficam de fora. */
    static Set<Integer> ids(Titulo.Tipo tipo, Collection<String> nomes) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (Genero g : TODOS) {
            if (nomes.contains(g.nome())) {
                if (tipo == Titulo.Tipo.FILME) {
                    ids.add(g.idFilme());
                } else {
                    ids.addAll(g.idsTv());
                }
            }
        }
        return ids;
    }

    static boolean temSerie(String nome) {
        return TODOS.stream().anyMatch(g -> g.nome().equals(nome) && !g.idsTv().isEmpty());
    }
}
