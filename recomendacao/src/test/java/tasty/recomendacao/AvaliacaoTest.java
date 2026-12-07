package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.jwt.Claim;
import io.quarkus.test.security.jwt.JwtSecurity;
import io.restassured.http.ContentType;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Seção 4.4: as avaliações ajustam o fator na próxima geração. Perfil e TMDB simulados como em RecomendacaoTest. */
@QuarkusTest
@TestSecurity(user = "301", roles = "USER")
@JwtSecurity(claims = @Claim(key = "sub", value = "301"))
class AvaliacaoTest {
    @InjectMock
    @RestClient
    PerfilClient perfil;

    @InjectMock
    @RestClient
    TmdbClient tmdb;

    @BeforeEach
    void simular() {
        RecomendacaoTest.simular(perfil, tmdb);
    }

    static Map<String, Object> avaliacao(Object tituloId, Boolean curtiu) {
        Map<String, Object> m = new HashMap<>();
        m.put("tituloId", tituloId);
        m.put("curtiu", curtiu);
        return m;
    }

    @Test
    void naoCurtiuBaixaOPesoDoGeneroSemRemoverENaoRecomendaDeNovo() {
        // antes: Terror 1,6 e Ficção científica 1,275 → Alien 2,875; Mad Max 1,65 (57); O Iluminado 1,6 (56)
        int iluminado = given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("filmes.titulo.nome", contains("Alien", "Mad Max", "O Iluminado", "Comédia romântica"))
                .body("filmes.score", contains(100, 57, 56, 0))
                .extract().path("filmes.find { it.titulo.nome == 'O Iluminado' }.titulo.id");

        given().contentType(ContentType.JSON).body(avaliacao(iluminado, false)).post("/avaliacoes")
                .then().statusCode(201).body("curtiu", is(false)).body("usuarioId", is(301));

        // depois: fator(Terror) = 0,8 → Terror 1,28. Continua no discover e no score do Alien, só que mais fraco:
        // Alien 2,555, então Mad Max sobe de 57 para 65. O Iluminado, avaliado, não volta.
        given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("filmes.titulo.nome", contains("Alien", "Mad Max", "Comédia romântica"))
                .body("filmes.score", contains(100, 65, 0))
                .body("filmes[0].justificativa", is("Porque você ouve Radiohead (Rock) → Terror"));
        verify(tmdb, times(2)).descobrirFilmes("28|878|27", 200, 1);

        // avaliar de novo substitui (não conta duas vezes)
        given().contentType(ContentType.JSON).body(avaliacao(iluminado, true)).post("/avaliacoes")
                .then().statusCode(200).body("curtiu", is(true));
        assertEquals(1L, (long) QuarkusTransaction.requiringNew().call(() -> Avaliacao.count("usuarioId", 301L)));
        given().get("/avaliacoes/301").then().statusCode(200)
                .body("size()", is(1)).body("[0].titulo.nome", is("O Iluminado"));
    }

    @Test
    void validacoesEAcesso() {
        given().contentType(ContentType.JSON).body(avaliacao(999999, true)).post("/avaliacoes").then().statusCode(404);
        given().contentType(ContentType.JSON).body(avaliacao(1, null)).post("/avaliacoes").then().statusCode(400);
        given().contentType(ContentType.JSON).body(avaliacao(null, true)).post("/avaliacoes").then().statusCode(400);
        given().get("/avaliacoes/302").then().statusCode(403);
    }
}
