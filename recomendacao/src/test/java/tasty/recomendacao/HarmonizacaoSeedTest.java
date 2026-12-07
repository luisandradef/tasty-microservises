package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
class HarmonizacaoSeedTest {
    static final Path ORIGINAL = Path.of("../docs/harmonizacao.csv");

    @Test
    void copiaNosResourcesEIdenticaAoDocs() throws IOException {
        try (var copia = Seed.class.getResourceAsStream(Seed.CSV)) {
            assertArrayEquals(Files.readAllBytes(ORIGINAL), copia.readAllBytes(),
                    "copie de novo docs/harmonizacao.csv para recomendacao/src/main/resources/");
        }
    }

    @Test
    void importaAs147Regras() {
        assertEquals(147L, (long) QuarkusTransaction.requiringNew().call(() -> Harmonizacao.count()));
        Harmonizacao h = QuarkusTransaction.requiringNew().call(() -> Harmonizacao
                .<Harmonizacao>find("generoMusical = ?1 and generoTmdb = ?2", "Alternativo/Indie", "Terror").firstResult());
        assertEquals(0.80, h.peso, 1e-9);
        assertEquals(25, Seed.GENEROS_MUSICAIS.size());
    }

    @Test
    void todoGeneroTmdbDoCsvEstaNaTabelaComOMesmoId() throws IOException {
        List<String> linhas = Files.readAllLines(ORIGINAL, StandardCharsets.UTF_8);
        for (String linha : linhas.subList(1, linhas.size())) {
            String[] c = linha.strip().split(",");
            int id = Integer.parseInt(c[2]);
            assertTrue(GenerosTmdb.TODOS.stream().anyMatch(g -> g.idFilme() == id && g.nome().equals(c[1])),
                    "gênero do CSV fora de GenerosTmdb: " + c[1] + " (" + id + ")");
        }
    }
}
