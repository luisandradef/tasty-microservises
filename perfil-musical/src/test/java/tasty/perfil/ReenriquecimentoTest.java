package tasty.perfil;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

/** MusicBrainz simulado: fora do ar no cadastro e de volta (ou não) na hora do reenriquecimento. */
@QuarkusTest
class ReenriquecimentoTest {
    @InjectMock
    @RestClient
    MusicBrainzClient client;

    @Inject
    Reenriquecimento reenriquecimento;

    ArtistaTest artistas = new ArtistaTest();

    @BeforeEach
    void usuario() {
        artistas.client = client;
        artistas.usuario();
    }

    long cadastrarComMusicBrainzForaDoAr(String nome) {
        doThrow(new ProcessingException("Connection refused")).when(client).buscar(anyString(), anyInt());
        return artistas.adicionar(nome).statusCode(201)
                .body("generos", empty()).body("enriquecimentoPendente", is(true))
                .extract().jsonPath().getLong("[0].id");
    }

    static ArtistaFavorito artista(long id) {
        return QuarkusTransaction.requiringNew().call(() -> ArtistaFavorito.findById(id));
    }

    @Test
    void artistaSalvoSemGenerosEEnriquecidoDepois() {
        long id = cadastrarComMusicBrainzForaDoAr("Ramones");

        artistas.musicBrainzDevolve("Ramones", "US", ArtistaTest.votos("punk", 10, "rock", 8), null);
        assertTrue(reenriquecimento.reenriquecer() >= 1);

        ArtistaFavorito a = artista(id);
        assertEquals("mbid-Ramones", a.mbid);
        assertEquals("Ramones", a.nomeEncontrado);
        assertEquals(false, a.enriquecimentoPendente);
        given().auth().oauth2(artistas.token).get("/perfis/" + artistas.id).then().statusCode(200)
                .body("artistas[0].generos.nome", containsInAnyOrder("Punk", "Rock"));
        assertEquals(0, reenriquecimento.reenriquecer());
    }

    @Test
    void comMusicBrainzAindaForaDoArParaNoPrimeiroErro() {
        long a = cadastrarComMusicBrainzForaDoAr("Artista A");
        long b = cadastrarComMusicBrainzForaDoAr("Artista B");

        assertEquals(0, reenriquecimento.reenriquecer());

        verify(client, times(3)).buscar(anyString(), anyInt()); // 2 cadastros + 1 tentativa (não insiste no lote)
        assertTrue(artista(a).enriquecimentoPendente);
        assertTrue(artista(b).enriquecimentoPendente);
    }

    @Test
    void artistaRemovidoAntesDoReenriquecimentoEIgnorado() {
        long id = cadastrarComMusicBrainzForaDoAr("Removido");
        given().auth().oauth2(artistas.token).delete("/perfis/" + artistas.id + "/artistas/" + id).then().statusCode(204);

        artistas.musicBrainzDevolve("Outro", "US", ArtistaTest.votos("rock", 1), null);
        reenriquecimento.reenriquecer();

        assertEquals(List.of(), QuarkusTransaction.requiringNew().call(() -> ArtistaFavorito.list("id", id)));
    }
}
