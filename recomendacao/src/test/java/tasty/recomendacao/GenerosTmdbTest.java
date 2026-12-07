package tasty.recomendacao;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static tasty.recomendacao.Titulo.Tipo.FILME;
import static tasty.recomendacao.Titulo.Tipo.SERIE;

class GenerosTmdbTest {
    @Test
    void filmeUsaOsIdsDeFilmeComPesoUm() {
        assertEquals(Map.of("Ação", 1.0, "Ficção científica", 1.0), GenerosTmdb.generos(FILME, List.of(28, 878)));
    }

    @Test
    void generoCompostoDaTvContaMeioParaCadaUm() {
        assertEquals(Map.of("Ação", 0.5, "Aventura", 0.5), GenerosTmdb.generos(SERIE, List.of(10759)));
        assertEquals(Map.of("Ficção científica", 0.5, "Fantasia", 0.5), GenerosTmdb.generos(SERIE, List.of(10765)));
        assertEquals(Map.of("Guerra", 1.0), GenerosTmdb.generos(SERIE, List.of(10768)));
        assertEquals(Map.of("Família", 1.0), GenerosTmdb.generos(SERIE, List.of(10762)));
        assertEquals(Map.of("Família", 1.0), GenerosTmdb.generos(SERIE, List.of(10751, 10762)));
        assertEquals(Map.of("Drama", 1.0, "Crime", 1.0), GenerosTmdb.generos(SERIE, List.of(18, 80)));
    }

    @Test
    void idDeFilmeNaoValeParaSerieENemOContrario() {
        assertEquals(Map.of(), GenerosTmdb.generos(SERIE, List.of(28, 878, 27)));
        assertEquals(Map.of(), GenerosTmdb.generos(FILME, List.of(10759, 10765)));
    }

    @Test
    void ignoraGenerosSemCorrespondencia() {
        assertEquals(Map.of("Comédia", 1.0), GenerosTmdb.generos(SERIE, List.of(10764, 10767, 35))); // Reality, Talk
        assertEquals(Map.of(), GenerosTmdb.generos(FILME, List.of()));
    }

    @Test
    void idsParaODiscover() {
        assertEquals(Set.of(878, 27), GenerosTmdb.ids(FILME, List.of("Ficção científica", "Terror")));
        assertEquals(Set.of(10765), GenerosTmdb.ids(SERIE, List.of("Ficção científica", "Fantasia", "Terror")));
        assertEquals(Set.of(10751, 10762), GenerosTmdb.ids(SERIE, List.of("Família")));
    }
}
