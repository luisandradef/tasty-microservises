package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.jwt.Claim;
import io.quarkus.test.security.jwt.JwtSecurity;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** perfil-musical e TMDB simulados; harmonizações reais do seed (Rock e Alternativo/Indie). */
@QuarkusTest
class RecomendacaoTest {
    @InjectMock
    @RestClient
    PerfilClient perfil;

    @InjectMock
    @RestClient
    TmdbClient tmdb;

    static TmdbClient.Item filme(int id, String titulo, Integer... generos) {
        return new TmdbClient.Item(id, null, titulo, null, "Sinopse", null, 7.5, List.of(generos), null);
    }

    static TmdbClient.Item serie(int id, String nome, Integer... generos) {
        return new TmdbClient.Item(id, null, null, nome, "Sinopse", null, 8.0, List.of(generos), null);
    }

    /**
     * Rock escolhido + Radiohead (Rock, Alternativo/Indie): pesoTmdb Terror 1,6; Ficção científica 1,275; Ação 0,375;
     * Faroeste, Guerra, Mistério e Thriller 0,3. O discover recebe Terror, Ficção científica e Ação (filmes) e, como
     * série não tem Terror, Ação, Ficção científica e Faroeste (séries).
     */
    @BeforeEach
    void simular() {
        simular(perfil, tmdb);
    }

    static void simular(PerfilClient perfil, TmdbClient tmdb) {
        when(perfil.perfil(anyLong())).thenReturn(new PerfilClient.Perfil(
                List.of(new PerfilClient.Genero("Rock")),
                List.of(new PerfilClient.Artista("radiohead", "Radiohead",
                        List.of(new PerfilClient.Genero("Rock"), new PerfilClient.Genero("Alternativo/Indie"))))));
        // toda página devolve os mesmos títulos: o resultado não pode duplicar
        when(tmdb.descobrirFilmes(anyString(), anyInt(), anyInt())).thenReturn(new TmdbClient.Pagina(List.of(
                filme(348, "Alien", 27, 878), filme(76341, "Mad Max", 28, 878),
                filme(1001, "Comédia romântica", 35, 10749), filme(694, "O Iluminado", 27))));
        when(tmdb.descobrirSeries(anyString(), anyInt(), anyInt())).thenReturn(new TmdbClient.Pagina(List.of(
                serie(66732, "Stranger Things", 10765, 18, 9648), serie(63247, "Westworld", 37))));
    }

    @Test
    @TestSecurity(user = "201", roles = "USER")
    @JwtSecurity(claims = @Claim(key = "sub", value = "201"))
    void geraFilmesESeriesRanqueadosSeparadamente() {
        // O Iluminado já foi avaliado (curtiu, Terror): não volta como sugestão e o fator de Terror sobe para 1,1
        QuarkusTransaction.requiringNew().run(() -> {
            Avaliacao a = new Avaliacao();
            a.usuarioId = 201L;
            a.curtiu = true;
            a.titulo = TituloResource.gravar(Titulo.Tipo.FILME, filme(694, "O Iluminado", 27));
            a.persist();
        });

        given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("filmes.titulo.nome", contains("Alien", "Mad Max", "Comédia romântica"))
                .body("filmes.score", contains(100, 54, 0)) // Mad Max 1,65 / Alien (1,6 × 1,1 + 1,275)
                .body("filmes.nivel", contains("COMBINA_TOTALMENTE", "EXPLORAR", "EXPLORAR"))
                .body("filmes[0].mensagem", is("Combina totalmente com você"))
                .body("filmes[0].justificativa", is("Porque você ouve Radiohead (Rock) → Terror"))
                .body("filmes.titulo.tipo", everyItem(is("FILME")))
                .body("series.titulo.nome", contains("Stranger Things", "Westworld"))
                .body("series.score", contains(100, 32))
                .body("series[0].titulo.generos.'Ficção científica'", is(0.5f))
                .body("series[1].nivel", is("EXPLORAR"));

        for (int pagina = 1; pagina <= 3; pagina++) {
            verify(tmdb).descobrirFilmes("28|878|27", 200, pagina);
            verify(tmdb).descobrirSeries("10759|10765|37", 200, pagina);
        }
        verify(perfil).perfil(201L);
        assertEquals(5L, (long) QuarkusTransaction.requiringNew().call(() -> Recomendacao.count("usuarioId", 201L)));

        given().get("/recomendacoes/201").then().statusCode(200)
                .body("score", contains(100, 100, 54, 32, 0));
    }

    @Test
    @TestSecurity(user = "202", roles = "USER")
    @JwtSecurity(claims = @Claim(key = "sub", value = "202"))
    void perfilVazioDa400() {
        when(perfil.perfil(202L)).thenReturn(new PerfilClient.Perfil(List.of(), List.of()));

        given().post("/recomendacoes/gerar").then().statusCode(400);
        verify(tmdb, never()).descobrirFilmes(anyString(), anyInt(), anyInt());
    }

    @Test
    @TestSecurity(user = "203", roles = "USER")
    @JwtSecurity(claims = @Claim(key = "sub", value = "203"))
    void historicoSoDoProprioUsuario() {
        given().get("/recomendacoes/203").then().statusCode(200).body("", empty());
        given().get("/recomendacoes/201").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "1", roles = "ADMIN")
    @JwtSecurity(claims = @Claim(key = "sub", value = "1"))
    void adminVeHistoricoDeQualquerUm() {
        given().get("/recomendacoes/203").then().statusCode(200);
    }

    @Test
    void semTokenAcessoNegado() {
        given().post("/recomendacoes/gerar").then().statusCode(401);
        given().get("/recomendacoes/1").then().statusCode(401);
        verify(perfil, never()).perfil(eq(1L));
    }
}
