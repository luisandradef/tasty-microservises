package tasty.perfil;

import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static tasty.perfil.FakeMusicBrainz.recebidas;
import static tasty.perfil.FakeMusicBrainz.responder;

@QuarkusTest
@WithTestResource(FakeMusicBrainz.class)
class MusicBrainzHttpTest {
    static final String BUSCA = "{\"artists\":[{\"id\":\"abc\",\"name\":\"Kevinho\",\"score\":100}]}";
    static final String ARTISTA = "{\"id\":\"abc\",\"name\":\"Kevinho\",\"country\":\"BR\",\"area\":{\"iso-3166-1-codes\":[\"BR\"]},"
            + "\"genres\":[{\"name\":\"funk carioca\",\"count\":1},{\"name\":\"funk ostentação\",\"count\":1}],\"tags\":[]}";

    @Inject
    MusicBrainz musicBrainz;

    @BeforeEach
    void limpar() {
        FakeMusicBrainz.limpar();
    }

    @Test
    void repeteApos503ComUserAgentEEspacamento() {
        responder(503, "{}");
        responder(200, BUSCA);
        responder(200, ARTISTA);

        MusicBrainz.Resultado r = musicBrainz.buscarGeneros("MC Kevinho");

        assertEquals(new MusicBrainz.Resultado("abc", "Kevinho", List.of("funk carioca", "funk ostentação"), false), r);
        assertEquals(3, recebidas.size());
        recebidas.forEach(q -> assertEquals("TASTY/0.1 ( teste )", q.userAgent()));
        String busca = recebidas.get(1).uri();
        assertTrue(busca.startsWith("/artist?") && busca.contains("Kevinho") && busca.contains("limit=1") && busca.contains("fmt=json"), busca);
        String lookup = recebidas.get(2).uri();
        assertTrue(lookup.startsWith("/artist/abc?") && lookup.contains("inc=genres") && lookup.contains("tags") && lookup.contains("fmt=json"), lookup);
        assertTrue(recebidas.get(1).instante() - recebidas.get(0).instante() >= 2000, "espera do @Retry");
        assertTrue(recebidas.get(2).instante() - recebidas.get(1).instante() >= 1000, "1 req/s");
    }

    @Test
    void desisteDepoisDeDuasRepeticoes() {
        responder(503, "{}");
        responder(503, "{}");
        responder(503, "{}");

        assertTrue(musicBrainz.buscarGeneros("Radiohead").falhou());
        assertEquals(3, recebidas.size());
    }

    @Test
    void naoRepeteOutrosErros() {
        responder(400, "{}");

        assertTrue(musicBrainz.buscarGeneros("Radiohead").falhou());
        assertEquals(1, recebidas.size());
    }

    @Test
    void respeitaUmaRequisicaoPorSegundo() {
        for (int i = 0; i < 3; i++) {
            responder(200, "{\"artists\":[]}");
        }
        musicBrainz.buscarGeneros("a");
        musicBrainz.buscarGeneros("b");
        musicBrainz.buscarGeneros("c");

        assertEquals(3, recebidas.size());
        for (int i = 1; i < 3; i++) {
            long intervalo = recebidas.get(i).instante() - recebidas.get(i - 1).instante();
            assertTrue(intervalo >= 1000, "intervalo de " + intervalo + " ms");
        }
    }
}
