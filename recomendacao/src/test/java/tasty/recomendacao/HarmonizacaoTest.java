package tasty.recomendacao;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

/** Jazz → Drama/Comédia não existem no CSV e nenhum outro teste usa Jazz: as regras criadas aqui não os afetam. */
@QuarkusTest
class HarmonizacaoTest {
    static Map<String, Object> regra(String tmdb, double peso) {
        return Map.of("generoMusical", "Jazz", "generoTmdb", tmdb, "peso", peso);
    }

    @Test
    @TestSecurity(user = "1", roles = "USER")
    void userNaoAcessaEndpointDeAdmin() {
        given().get("/harmonizacoes").then().statusCode(403);
        given().contentType(ContentType.JSON).body(regra("Drama", 0.5)).post("/harmonizacoes").then().statusCode(403);
        given().contentType(ContentType.JSON).body(regra("Drama", 0.5)).put("/harmonizacoes/1").then().statusCode(403);
        given().delete("/harmonizacoes/1").then().statusCode(403);
    }

    @Test
    void semTokenAcessoNegado() {
        given().get("/harmonizacoes").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "1", roles = "ADMIN")
    void adminCriaEditaERemove() {
        given().get("/harmonizacoes").then().statusCode(200)
                .body("size()", greaterThanOrEqualTo(147))
                .body("find { it.generoMusical == 'Alternativo/Indie' && it.generoTmdb == 'Terror' }.peso", is(0.8f));

        int id = given().contentType(ContentType.JSON).body(regra("Drama", 0.5)).post("/harmonizacoes")
                .then().statusCode(201).body("generoTmdb", is("Drama")).extract().path("id");
        int outra = given().contentType(ContentType.JSON).body(regra("Comédia", 0.3)).post("/harmonizacoes")
                .then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).body(regra("Drama", 0.9)).post("/harmonizacoes").then().statusCode(409);

        given().contentType(ContentType.JSON).body(regra("Drama", 0.6)).put("/harmonizacoes/" + id)
                .then().statusCode(200).body("peso", is(0.6f));
        given().contentType(ContentType.JSON).body(regra("Comédia", 0.6)).put("/harmonizacoes/" + id).then().statusCode(409);

        given().delete("/harmonizacoes/" + id).then().statusCode(204);
        given().delete("/harmonizacoes/" + outra).then().statusCode(204);
        given().delete("/harmonizacoes/" + id).then().statusCode(404);
        given().contentType(ContentType.JSON).body(regra("Drama", 0.5)).put("/harmonizacoes/" + id).then().statusCode(404);
    }

    @Test
    @TestSecurity(user = "1", roles = "ADMIN")
    void validacoes() {
        given().contentType(ContentType.JSON).body(regra("Novela", 0.5)).post("/harmonizacoes").then().statusCode(400);
        given().contentType(ContentType.JSON).body(Map.of("generoMusical", "Jaz", "generoTmdb", "Drama", "peso", 0.5))
                .post("/harmonizacoes").then().statusCode(400);
        given().contentType(ContentType.JSON).body(regra("Drama", 1.5)).post("/harmonizacoes").then().statusCode(400);
        given().contentType(ContentType.JSON).body(regra("Drama", 0)).post("/harmonizacoes").then().statusCode(400);
        given().contentType(ContentType.JSON).body(Map.of("generoTmdb", "Drama", "peso", 0.5)).post("/harmonizacoes")
                .then().statusCode(400);
    }
}
