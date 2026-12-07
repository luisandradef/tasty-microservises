package tasty.recomendacao;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

@QuarkusTest
class SmokeTest {
    @Test
    void sobeComBancoEOpenApi() {
        given().when().get("/q/openapi").then().statusCode(200);
    }
}
