package tasty.perfil;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.ServiceUnavailableException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** MusicBrainz simulado (mock do Rest Client): nenhum teste chama a API real. */
@QuarkusTest
class ArtistaTest {
    @InjectMock
    @RestClient
    MusicBrainzClient client;

    long id;
    String token;

    @BeforeEach
    void usuario() {
        String email = AuthTest.novoEmail();
        id = AuthTest.registrar(email);
        token = AuthTest.login(email, AuthTest.SENHA);
    }

    static List<MusicBrainzClient.Voto> votos(Object... nomeContagem) {
        return java.util.stream.IntStream.range(0, nomeContagem.length / 2)
                .mapToObj(i -> new MusicBrainzClient.Voto((String) nomeContagem[2 * i], (Integer) nomeContagem[2 * i + 1]))
                .toList();
    }

    /** O MusicBrainz encontra o artista `nomeMb` com estes gêneros e tags. */
    void musicBrainzDevolve(String nomeMb, String pais, List<MusicBrainzClient.Voto> generos, List<MusicBrainzClient.Voto> tags) {
        String mbid = "mbid-" + nomeMb;
        // doReturn: funciona mesmo se o mock já estiver configurado para lançar (ver ReenriquecimentoTest)
        doReturn(new MusicBrainzClient.Busca(List.of(new MusicBrainzClient.Artista(mbid, nomeMb, 100, null, null, null, null))))
                .when(client).buscar(anyString(), anyInt());
        doReturn(new MusicBrainzClient.Artista(mbid, nomeMb, null, pais, null, generos, tags))
                .when(client).artista(mbid, "genres tags");
    }

    ValidatableResponse adicionarTodos(String... nomes) {
        return given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("nomes", List.of(nomes)))
                .post("/perfis/" + id + "/artistas").then();
    }

    ValidatableResponse adicionar(String nome) {
        return adicionarTodos(nome).rootPath("[0]");
    }

    @Test
    void artistaComGenerosMapeados() {
        musicBrainzDevolve("Ramones", "US", votos("punk rock", 25, "punk", 6, "Rock", 7, "garage punk", 9), null);

        long artistaId = adicionar("ramones").statusCode(201)
                .body("nome", is("ramones"))
                .body("nomeEncontrado", is("Ramones"))
                .body("mbid", is("mbid-Ramones"))
                .body("generos.nome", containsInAnyOrder("Punk", "Rock"))
                .body("enriquecimentoPendente", is(false))
                .extract().jsonPath().getLong("[0].id");

        given().auth().oauth2(token).get("/perfis/" + id).then().statusCode(200)
                .body("artistas.nome", contains("ramones"));
        adicionar("RAMONES").statusCode(409);
        given().auth().oauth2(token).delete("/perfis/" + id + "/artistas/" + artistaId).then().statusCode(204);
        given().auth().oauth2(token).get("/perfis/" + id).then().body("artistas", empty());
    }

    @Test
    void variosArtistasDeUmaVez() {
        when(client.buscar(anyString(), anyInt())).thenReturn(new MusicBrainzClient.Busca(List.of()));

        adicionarTodos("Radiohead", " Anitta ").statusCode(201).body("nome", contains("Radiohead", "Anitta"));
        verify(client, times(2)).buscar(anyString(), anyInt());
        given().auth().oauth2(token).get("/perfis/" + id).then()
                .body("artistas.nome", containsInAnyOrder("Radiohead", "Anitta"));
    }

    @Test
    void listaComRepetidoOuJaNoPerfilNaoSalvaNenhum() {
        when(client.buscar(anyString(), anyInt())).thenReturn(new MusicBrainzClient.Busca(List.of()));
        adicionar("Radiohead").statusCode(201);

        adicionarTodos("Anitta", "anitta").statusCode(409);
        adicionarTodos("Anitta", "RADIOHEAD").statusCode(409);
        adicionarTodos().statusCode(400);
        adicionarTodos("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11").statusCode(400);
        verify(client, times(1)).buscar(anyString(), anyInt());
        given().auth().oauth2(token).get("/perfis/" + id).then().body("artistas.nome", contains("Radiohead"));
    }

    @Test
    void corteDe25PorCentoIgnoraGenerosSecundarios() {
        musicBrainzDevolve("Madonna", "US", votos("pop", 33, "dance-pop", 14, "jazz", 2, "country", 1), null);

        adicionar("Madonna").statusCode(201).body("generos.nome", contains("Pop"));
    }

    @Test
    void artistaSoComGenerosSemCorrespondencia() {
        musicBrainzDevolve("Macintosh Plus", "US", votos("vaporwave", 3, "plunderphonics", 1), null);

        adicionar("Macintosh Plus").statusCode(201)
                .body("mbid", is("mbid-Macintosh Plus"))
                .body("generos", empty());
    }

    @Test
    void funkDeArtistaBrasileiroEFunkBrasileiro() {
        musicBrainzDevolve("Anitta", "BR", votos("funk", 4, "pop", 3, "latin", 2), null);

        adicionar("Anitta").statusCode(201).body("generos.nome", containsInAnyOrder("Funk brasileiro", "Pop"));
    }

    @Test
    void funkDeArtistaEstrangeiroERnbSoul() {
        musicBrainzDevolve("Marvin Gaye", "US", votos("soul", 15, "funk", 7), null);

        adicionar("Marvin Gaye").statusCode(201).body("generos.nome", contains("R&B/Soul"));
    }

    @Test
    void semGenerosUsaAsTagsComOMesmoCorte() {
        musicBrainzDevolve("Paulinho da Viola", "BR", List.of(),
                votos("brazilian", 6, "samba", 4, "mpb", 2, "choro", 1));

        adicionar("Paulinho da Viola").statusCode(201).body("generos.nome", containsInAnyOrder("Samba", "MPB"));
    }

    @Test
    void artistaNaoEncontrado() {
        when(client.buscar(anyString(), anyInt())).thenReturn(new MusicBrainzClient.Busca(List.of()));

        adicionar("Banda Que Não Existe").statusCode(201)
                .body("mbid", nullValue())
                .body("nomeEncontrado", nullValue())
                .body("generos", empty())
                .body("enriquecimentoPendente", is(false)); // não encontrado não é falha: não adianta tentar de novo
        verify(client, never()).artista(anyString(), anyString());
    }

    @Test
    void musicBrainzForaDoAr() {
        when(client.buscar(anyString(), anyInt())).thenThrow(new ProcessingException("Connection refused"));

        adicionar("Radiohead").statusCode(201)
                .body("nome", is("Radiohead"))
                .body("mbid", nullValue())
                .body("generos", empty())
                .body("enriquecimentoPendente", is(true));
    }

    @Test
    void falhaNaSegundaChamadaTambemSalvaSemGeneros() {
        when(client.buscar(anyString(), anyInt())).thenReturn(new MusicBrainzClient.Busca(List.of(
                new MusicBrainzClient.Artista("mbid-x", "X", 100, null, null, null, null))));
        when(client.artista(anyString(), anyString())).thenThrow(new ServiceUnavailableException());

        adicionar("X").statusCode(201).body("mbid", nullValue()).body("generos", empty())
                .body("enriquecimentoPendente", is(true));
    }
}
