package tasty.recomendacao;

import java.util.*;

import static java.util.Comparator.comparingDouble;

/**
 * Lógica de recomendação da seção 4 da proposta, sem banco nem HTTP, com os ajustes aprovados:
 * o score usa só os 2 gêneros de maior contribuição do título, cada gênero pesa conforme sua presença
 * no título (Titulo.generos) e filmes e séries são ranqueados separadamente (uma chamada de ranquear por tipo).
 */
final class Afinidade {
    static final double PESO_GENERO_ESCOLHIDO = 1.0;
    static final double PESO_POR_ARTISTA = 0.5;
    static final int GENEROS_NO_SCORE = 2;

    record Pontuado(Titulo titulo, double bruto, int score, Recomendacao.Nivel nivel, String justificativa) {}

    final PerfilClient.Perfil perfil;
    final List<Harmonizacao> regras;
    final Map<String, Double> pesoMusical;
    final Map<String, Double> pesoTmdb;
    final Map<String, Double> fatores;

    Afinidade(PerfilClient.Perfil perfil, List<Harmonizacao> regras, List<Avaliacao> avaliacoes) {
        this.perfil = perfil;
        this.regras = regras;
        this.pesoMusical = pesoMusical(perfil);
        this.pesoTmdb = pesoTmdb(pesoMusical, regras);
        this.fatores = fatores(avaliacoes);
    }

    /** 4.1: gênero escolhido vale 1,0; cada artista favorito soma 0,5 a cada gênero dele. */
    static Map<String, Double> pesoMusical(PerfilClient.Perfil perfil) {
        Map<String, Double> peso = new HashMap<>();
        lista(perfil.generos()).forEach(g -> peso.merge(g.nome(), PESO_GENERO_ESCOLHIDO, Double::sum));
        for (PerfilClient.Artista a : lista(perfil.artistas())) {
            lista(a.generos()).forEach(g -> peso.merge(g.nome(), PESO_POR_ARTISTA, Double::sum));
        }
        return peso;
    }

    /** 4.2: pesoTmdb(g) = Σ pesoMusical(m) × harmonizacao(m → g).peso */
    static Map<String, Double> pesoTmdb(Map<String, Double> pesoMusical, List<Harmonizacao> regras) {
        Map<String, Double> peso = new HashMap<>();
        for (Harmonizacao r : regras) {
            Double m = pesoMusical.get(r.generoMusical);
            if (m != null) {
                peso.merge(r.generoTmdb, m * r.peso, Double::sum);
            }
        }
        return peso;
    }

    /** 4.4: limitar(1 + 0,1 × curtidas − 0,2 × naoCurtidas, 0,3, 1,5) */
    static double fator(long curtidas, long naoCurtidas) {
        return Math.clamp(1 + 0.1 * curtidas - 0.2 * naoCurtidas, 0.3, 1.5);
    }

    /** Fator de cada gênero do TMDB a partir das avaliações do usuário (gênero sem avaliação: 1,0). */
    static Map<String, Double> fatores(List<Avaliacao> avaliacoes) {
        Map<String, long[]> contagem = new HashMap<>(); // [curtidas, naoCurtidas]
        for (Avaliacao a : avaliacoes) {
            for (String g : a.titulo.generos.keySet()) {
                contagem.computeIfAbsent(g, k -> new long[2])[a.curtiu ? 0 : 1]++;
            }
        }
        Map<String, Double> fatores = new HashMap<>();
        contagem.forEach((g, c) -> fatores.put(g, fator(c[0], c[1])));
        return fatores;
    }

    double fator(String generoTmdb) {
        return fatores.getOrDefault(generoTmdb, 1.0);
    }

    /** Gêneros do TMDB do mais para o menos relevante (pesoTmdb × fator): usados para buscar candidatos. */
    List<String> generosPreferidos() {
        return pesoTmdb.keySet().stream()
                .sorted(comparingDouble((String g) -> pesoTmdb.get(g) * fator(g)).reversed().thenComparing(g -> g))
                .toList();
    }

    /** Contribuição de cada gênero do título: pesoTmdb(g) × fator(g) × peso de g no título. */
    Map<String, Double> contribuicoes(Titulo t) {
        Map<String, Double> c = new HashMap<>();
        t.generos.forEach((g, pesoNoTitulo) -> c.put(g, pesoTmdb.getOrDefault(g, 0.0) * fator(g) * pesoNoTitulo));
        return c;
    }

    /** 4.5 ajustado: soma das 2 maiores contribuições (um título com muitos gêneros fracos não vence por quantidade). */
    double scoreBruto(Titulo t) {
        return contribuicoes(t).values().stream()
                .sorted(Comparator.reverseOrder())
                .limit(GENEROS_NO_SCORE)
                .mapToDouble(Double::doubleValue)
                .sum();
    }

    /** Desempate antes da notaMedia: a 3ª maior contribuição (0 se o título tiver menos de 3 gêneros). */
    double terceiroGenero(Titulo t) {
        return contribuicoes(t).values().stream()
                .sorted(Comparator.reverseOrder())
                .skip(GENEROS_NO_SCORE)
                .findFirst()
                .orElse(0.0);
    }

    static int normalizar(double bruto, double maior) {
        return maior <= 0 ? 0 : (int) Math.round(100 * bruto / maior);
    }

    /** Ordena um tipo de título (só filmes ou só séries): maior bruto vale 100; empate → 3º gênero → maior notaMedia. */
    List<Pontuado> ranquear(Collection<Titulo> titulos) {
        Map<Titulo, Double> brutos = new HashMap<>();
        titulos.forEach(t -> brutos.put(t, scoreBruto(t)));
        List<Titulo> ordem = titulos.stream()
                .sorted(comparingDouble((Titulo t) -> brutos.get(t))
                        .thenComparingDouble(this::terceiroGenero)
                        .thenComparingDouble(t -> t.notaMedia == null ? 0 : t.notaMedia)
                        .reversed())
                .toList();
        double maior = ordem.isEmpty() ? 0 : brutos.get(ordem.getFirst());
        return ordem.stream().map(t -> {
            int score = normalizar(brutos.get(t), maior);
            return new Pontuado(t, brutos.get(t), score, Recomendacao.Nivel.de(score), justificativa(t));
        }).toList();
    }

    /**
     * 4.6: parte do gênero do título que mais contribuiu e do gênero musical que mais pesou nele;
     * cita os artistas desse gênero ou, se não houver, o gênero escolhido.
     */
    String justificativa(Titulo t) {
        Optional<Map.Entry<String, Double>> principal = contribuicoes(t).entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .max(Map.Entry.<String, Double>comparingByValue().thenComparing(Map.Entry::getKey, Comparator.reverseOrder()));
        if (principal.isEmpty()) {
            return "Título popular para você explorar";
        }
        String generoTmdb = principal.get().getKey();
        String musical = regras.stream()
                .filter(r -> r.generoTmdb.equals(generoTmdb) && pesoMusical.containsKey(r.generoMusical))
                .max(comparingDouble((Harmonizacao r) -> pesoMusical.get(r.generoMusical) * r.peso)
                        .thenComparing(r -> r.generoMusical, Comparator.reverseOrder()))
                .orElseThrow().generoMusical;
        List<String> artistas = lista(perfil.artistas()).stream()
                .filter(a -> lista(a.generos()).stream().anyMatch(g -> g.nome().equals(musical)))
                .map(a -> a.nomeEncontrado() != null ? a.nomeEncontrado() : a.nome())
                .toList();
        return artistas.isEmpty()
                ? "Porque você gosta de " + musical + " → " + generoTmdb
                : "Porque você ouve " + juntar(artistas) + " (" + musical + ") → " + generoTmdb;
    }

    /** "A", "A e B", "A, B e C" (no máximo 3 nomes). */
    static String juntar(List<String> nomes) {
        List<String> n = nomes.subList(0, Math.min(3, nomes.size()));
        return n.size() == 1 ? n.getFirst()
                : String.join(", ", n.subList(0, n.size() - 1)) + " e " + n.getLast();
    }

    private static <T> List<T> lista(List<T> l) {
        return l == null ? List.of() : l;
    }
}
