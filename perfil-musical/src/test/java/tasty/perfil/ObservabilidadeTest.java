package tasty.perfil;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class ObservabilidadeTest {
    @Test
    void healthComBanco() {
        given().get("/q/health/ready").then().statusCode(200)
                .body("status", is("UP"))
                .body("checks.find { it.name.contains('Database') }.status", is("UP"));
        given().get("/q/health/live").then().statusCode(200).body("status", is("UP"));
    }

    @Test
    void devolveOCorrelationIdRecebidoOuGeraUm() {
        given().header(CorrelationId.HEADER, "vindo-do-recomendacao").get("/generos").then().statusCode(200)
                .header(CorrelationId.HEADER, "vindo-do-recomendacao");

        String gerado = given().get("/generos").then().extract().header(CorrelationId.HEADER);
        assertTrue(gerado.matches("[0-9a-f-]{36}"), gerado);
        String trocado = given().header(CorrelationId.HEADER, "a b").get("/generos").then().extract().header(CorrelationId.HEADER);
        assertTrue(trocado.matches("[0-9a-f-]{36}"), trocado);
    }
}
