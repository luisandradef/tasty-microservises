package tasty.recomendacao;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static tasty.recomendacao.Recomendacao.Nivel.*;

/** Seção 4 da proposta (com os ajustes aprovados), sem banco e sem HTTP. */
class AfinidadeTest {
    static final double D = 1e-9;

    static PerfilClient.Perfil perfil(List<String> generos, PerfilClient.Artista... artistas) {
        return new PerfilClient.Perfil(generos.stream().map(PerfilClient.Genero::new).toList(), List.of(artistas));
    }

    static PerfilClient.Artista artista(String nome, String... generos) {
        return new PerfilClient.Artista(nome.toLowerCase(), nome, Arrays.stream(generos).map(PerfilClient.Genero::new).toList());
    }

    static Harmonizacao regra(String musical, String tmdb, double peso) {
        Harmonizacao h = new Harmonizacao();
        h.generoMusical = musical;
        h.generoTmdb = tmdb;
        h.peso = peso;
        return h;
    }

    static Titulo titulo(String nome, Double nota, Map<String, Double> generos) {
        Titulo t = new Titulo();
        t.nome = nome;
        t.notaMedia = nota;
        t.generos.putAll(generos);
        return t;
    }

    static Titulo filme(String nome, String... generos) {
        Map<String, Double> g = new HashMap<>();
        for (String s : generos) {
            g.put(s, 1.0);
        }
        return titulo(nome, 7.0, g);
    }

    static Avaliacao avaliacao(boolean curtiu, String... generos) {
        Avaliacao a = new Avaliacao();
        a.curtiu = curtiu;
        a.titulo = filme("avaliado", generos);
        return a;
    }

    /** Usuário que escolheu só o gênero "X" (peso 1,0); as regras X → g fazem pesoTmdb(g) = peso. */
    static Afinidade comPesoTmdb(Map<String, Double> pesoTmdb, Avaliacao... avaliacoes) {
        List<Harmonizacao> regras = new ArrayList<>();
        pesoTmdb.forEach((g, p) -> regras.add(regra("X", g, p)));
        return new Afinidade(perfil(List.of("X")), regras, List.of(avaliacoes));
    }

    // 4.1
    @Test
    void generoEscolhidoValeUmEArtistaMeioQueAcumula() {
        Map<String, Double> peso = Afinidade.pesoMusical(perfil(List.of("Rock"),
                artista("Radiohead", "Rock", "Alternativo/Indie"), artista("Ramones", "Rock", "Punk"), artista("Muse", "Rock")));

        assertEquals(2.5, peso.get("Rock"), D);
        assertEquals(0.5, peso.get("Punk"), D);
        assertEquals(0.5, peso.get("Alternativo/Indie"), D);
        assertEquals(3, peso.size());
    }

    // 4.2
    @Test
    void pesoTmdbSomaPesoMusicalVezesHarmonizacao() {
        Map<String, Double> peso = Afinidade.pesoTmdb(Map.of("Rock", 2.0, "Pop", 1.0), List.of(
                regra("Rock", "Drama", 0.5), regra("Pop", "Drama", 0.4), regra("Pop", "Romance", 1.0),
                regra("Jazz", "Mistério", 1.0)));

        assertEquals(Map.of("Drama", 1.4, "Romance", 1.0).keySet(), peso.keySet());
        assertEquals(1.4, peso.get("Drama"), D);
        assertEquals(1.0, peso.get("Romance"), D);
    }

    // 4.4
    @Test
    void fatorDasAvaliacoesComLimites() {
        assertEquals(1.0, Afinidade.fator(0, 0), D);
        assertEquals(1.3, Afinidade.fator(3, 0), D);
        assertEquals(0.8, Afinidade.fator(0, 1), D);
        assertEquals(1.1, Afinidade.fator(3, 1), D);  // um "não curtiu" desfaz dois "curtiu"
        assertEquals(1.5, Afinidade.fator(10, 0), D);
        assertEquals(0.3, Afinidade.fator(0, 4), D);  // mínimo: nunca descarta o gênero
    }

    @Test
    void fatorContaAvaliacoesPorGeneroDoTitulo() {
        Map<String, Double> f = Afinidade.fatores(List.of(
                avaliacao(false, "Drama", "Crime"), avaliacao(false, "Drama"), avaliacao(true, "Drama", "Comédia")));

        assertEquals(0.7, f.get("Drama"), D);  // 1 + 0,1 − 0,4
        assertEquals(0.8, f.get("Crime"), D);
        assertEquals(1.1, f.get("Comédia"), D);
        assertFalse(f.containsKey("Terror"));
    }

    @Test
    void scoreBrutoSomaSoOsDoisGenerosMaisFortes() {
        Afinidade a = comPesoTmdb(Map.of("Drama", 1.0, "Crime", 0.8, "Comédia", 0.5));

        assertEquals(1.8, a.scoreBruto(filme("t", "Drama", "Crime", "Comédia")), D);
        assertEquals(1.0, a.scoreBruto(filme("t", "Drama", "Terror")), D); // gênero fora do gosto contribui 0
        assertEquals(0.0, a.scoreBruto(filme("t", "Terror")), D);
    }

    @Test
    void cincoGenerosFracosNaoVencemDoisFortes() {
        Afinidade a = comPesoTmdb(Map.of("Drama", 0.5, "Crime", 0.5,
                "Comédia", 0.3, "Família", 0.3, "Animação", 0.3, "Música", 0.3, "Romance", 0.3));
        Titulo fracos = filme("Cinco fracos", "Comédia", "Família", "Animação", "Música", "Romance");
        Titulo fortes = filme("Dois fortes", "Drama", "Crime");

        // pela soma de todos os gêneros (fórmula original) os fracos venceriam: 1,5 contra 1,0
        assertTrue(a.contribuicoes(fracos).values().stream().mapToDouble(d -> d).sum() > a.scoreBruto(fortes));
        assertEquals(0.6, a.scoreBruto(fracos), D);
        assertEquals(1.0, a.scoreBruto(fortes), D);
        List<Afinidade.Pontuado> r = a.ranquear(List.of(fracos, fortes));
        assertEquals("Dois fortes", r.get(0).titulo().nome);
        assertEquals(100, r.get(0).score());
        assertEquals(60, r.get(1).score());
    }

    @Test
    void generoDeSerieDivididoContaMeio() {
        Afinidade a = comPesoTmdb(Map.of("Ficção científica", 1.0, "Fantasia", 1.0, "Drama", 0.4));
        Titulo serie = titulo("Série", 8.0, Map.of("Ficção científica", 0.5, "Fantasia", 0.5, "Drama", 1.0));

        assertEquals(1.0, a.scoreBruto(serie), D);
        assertEquals(2.0, a.scoreBruto(filme("Filme", "Ficção científica", "Fantasia", "Drama")), D);
    }

    @Test
    void avaliacoesAjustamOScore() {
        Afinidade a = comPesoTmdb(Map.of("Drama", 1.0, "Terror", 1.0),
                avaliacao(false, "Terror"), avaliacao(false, "Terror"), avaliacao(true, "Drama"));

        assertEquals(1.1, a.scoreBruto(filme("t", "Drama")), D);
        assertEquals(0.6, a.scoreBruto(filme("t", "Terror")), D);
        assertEquals(List.of("Drama", "Terror"), a.generosPreferidos());
    }

    @Test
    void normalizaPeloMaiorENiveisNasFronteiras() {
        Afinidade a = comPesoTmdb(Map.of("A", 2.0, "B", 1.7, "C", 1.68, "D", 1.2, "E", 1.18));
        List<Afinidade.Pontuado> r = a.ranquear(List.of(
                filme("e", "E"), filme("c", "C"), filme("a", "A"), filme("d", "D"), filme("b", "B")));

        assertEquals(List.of("a", "b", "c", "d", "e"), r.stream().map(p -> p.titulo().nome).toList());
        assertEquals(List.of(100, 85, 84, 60, 59), r.stream().map(Afinidade.Pontuado::score).toList());
        assertEquals(List.of(COMBINA_TOTALMENTE, COMBINA_TOTALMENTE, PROVAVEL, PROVAVEL, EXPLORAR),
                r.stream().map(Afinidade.Pontuado::nivel).toList());
        assertEquals("Veja mais do que você pode gostar", EXPLORAR.mensagem);
    }

    @Test
    void empateDesempataPelaNotaMedia() {
        Afinidade a = comPesoTmdb(Map.of("Drama", 1.0));
        List<Afinidade.Pontuado> r = a.ranquear(List.of(
                titulo("nota 6", 6.0, Map.of("Drama", 1.0)), titulo("nota 9", 9.0, Map.of("Drama", 1.0))));

        assertEquals("nota 9", r.get(0).titulo().nome);
        assertEquals(100, r.get(1).score());
    }

    @Test
    void empateDesempataPeloTerceiroGeneroAntesDaNota() {
        Afinidade a = comPesoTmdb(Map.of("Drama", 1.0, "Crime", 1.0, "Mistério", 0.3));
        List<Afinidade.Pontuado> r = a.ranquear(List.of(
                titulo("nota 9", 9.0, Map.of("Drama", 1.0, "Crime", 1.0)),
                titulo("com 3º gênero", 6.0, Map.of("Drama", 1.0, "Crime", 1.0, "Mistério", 1.0))));

        assertEquals("com 3º gênero", r.get(0).titulo().nome);
        assertEquals(List.of(100, 100), r.stream().map(Afinidade.Pontuado::score).toList()); // o 3º não entra no score
    }

    @Test
    void listaVaziaOuSemAfinidade() {
        Afinidade a = comPesoTmdb(Map.of("Drama", 1.0));

        assertEquals(List.of(), a.ranquear(List.of()));
        assertEquals(0, a.ranquear(List.of(filme("t", "Terror"))).getFirst().score());
    }

    // 4.6
    @Test
    void justificativaCitaOsArtistasDoGeneroQueMaisPesou() {
        Afinidade a = new Afinidade(
                perfil(List.of("Pop"), artista("Radiohead", "Alternativo/Indie"), artista("Arctic Monkeys", "Alternativo/Indie", "Rock")),
                List.of(regra("Alternativo/Indie", "Drama", 0.9), regra("Pop", "Drama", 0.3), regra("Pop", "Romance", 1.0)),
                List.of());

        assertEquals("Porque você ouve Radiohead e Arctic Monkeys (Alternativo/Indie) → Drama",
                a.justificativa(filme("t", "Drama", "Terror")));
        assertEquals("Porque você gosta de Pop → Romance", a.justificativa(filme("t", "Romance")));
        assertEquals("Título popular para você explorar", a.justificativa(filme("t", "Terror")));
    }

    @Test
    void juntarNomes() {
        assertEquals("A", Afinidade.juntar(List.of("A")));
        assertEquals("A e B", Afinidade.juntar(List.of("A", "B")));
        assertEquals("A, B e C", Afinidade.juntar(List.of("A", "B", "C", "D")));
    }
}
