package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.ws.rs.NotFoundException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** TMDB simulado (mock do Rest Client): nenhum teste chama a API real. */
@QuarkusTest
class TituloTest {
    @InjectMock
    @RestClient
    TmdbClient tmdb;

    static TmdbClient.Item filme(int id, String titulo, Double nota, Integer... generos) {
        return new TmdbClient.Item(id, "movie", titulo, null, "Sinopse de " + titulo, "/p" + id + ".jpg", nota, List.of(generos), null);
    }

    static TmdbClient.Item serie(int id, String nome, Integer... generos) {
        return new TmdbClient.Item(id, "tv", null, nome, "Sinopse de " + nome, null, 8.0, List.of(generos), null);
    }

    @Test
    @TestSecurity(user = "1", roles = "USER")
    void buscaGravaFilmesESeriesEIgnoraPessoas() {
        TmdbClient.Item pessoa = new TmdbClient.Item(5, "person", null, "Keanu Reeves", null, null, null, null, null);
        when(tmdb.buscar("matrix")).thenReturn(new TmdbClient.Pagina(List.of(
                filme(603, "Matrix", 8.2, 28, 878), serie(603, "Matrix: a série", 10765, 10759), pessoa)));

        given().queryParam("busca", "matrix").get("/titulos").then().statusCode(200)
                .body("size()", is(2))
                .body("find { it.tipo == 'FILME' }.nome", is("Matrix"))
                .body("find { it.tipo == 'FILME' }.generos", is(Map.of("Ação", 1.0f, "Ficção científica", 1.0f)))
                .body("find { it.tipo == 'FILME' }.posterUrl", is("https://image.tmdb.org/t/p/w500/p603.jpg"))
                .body("find { it.tipo == 'SERIE' }.generos", is(Map.of("Ação", 0.5f, "Aventura", 0.5f, "Ficção científica", 0.5f, "Fantasia", 0.5f)))
                .body("find { it.tipo == 'SERIE' }.posterUrl", nullValue());
    }

    @Test
    @TestSecurity(user = "1", roles = "USER")
    void buscaDeNovoAtualizaOCacheSemDuplicar() {
        when(tmdb.buscar("duna")).thenReturn(new TmdbClient.Pagina(List.of(filme(438631, "Duna", 7.8, 878))));
        long id = given().queryParam("busca", "duna").get("/titulos").then().statusCode(200)
                .extract().jsonPath().getLong("[0].id");

        when(tmdb.buscar("duna")).thenReturn(new TmdbClient.Pagina(List.of(filme(438631, "Duna: Parte Um", 7.9, 878, 12))));
        given().queryParam("busca", "duna").get("/titulos").then().statusCode(200)
                .body("[0].id", is((int) id))
                .body("[0].nome", is("Duna: Parte Um"))
                .body("[0].notaMedia", is(7.9f))
                .body("[0].generos.keySet()", containsInAnyOrder("Ficção científica", "Aventura"));
        assertEquals(1L, (long) QuarkusTransaction.requiringNew().call(() -> Titulo.count("tmdbId", 438631)));
    }

    @Test
    @TestSecurity(user = "1", roles = "USER")
    void detalheSoVaiAoTmdbSeNaoEstiverNoCache() {
        TmdbClient.Item breakingBad = new TmdbClient.Item(1396, null, null, "Breaking Bad", "Sinopse", "/bb.jpg", 8.9, null,
                List.of(new TmdbClient.Genero(18, "Drama"), new TmdbClient.Genero(80, "Crime")));
        when(tmdb.serie(1396)).thenReturn(breakingBad);

        for (int i = 0; i < 2; i++) {
            given().queryParam("tipo", "SERIE").get("/titulos/1396").then().statusCode(200)
                    .body("nome", is("Breaking Bad"))
                    .body("tmdbId", is(1396))
                    .body("generos.keySet()", containsInAnyOrder("Drama", "Crime"));
        }
        verify(tmdb, times(1)).serie(1396);
        verify(tmdb, never()).filme(anyInt());
    }

    @Test
    @TestSecurity(user = "1", roles = "USER")
    void detalheDeTituloInexistenteNoTmdbDa404() {
        when(tmdb.filme(999999)).thenThrow(new NotFoundException("Título não encontrado no TMDB"));

        given().queryParam("tipo", "FILME").get("/titulos/999999").then().statusCode(404);
    }

    @Test
    @TestSecurity(user = "1", roles = "USER")
    void parametrosObrigatorios() {
        given().get("/titulos").then().statusCode(400);
        given().queryParam("busca", " ").get("/titulos").then().statusCode(400);
        given().get("/titulos/603").then().statusCode(400);
        given().queryParam("tipo", "LIVRO").get("/titulos/603").then().statusCode(404);
    }

    @Test
    void semTokenAcessoNegado() {
        given().queryParam("busca", "x").get("/titulos").then().statusCode(401);
        given().queryParam("tipo", "FILME").get("/titulos/603").then().statusCode(401);
    }
}
