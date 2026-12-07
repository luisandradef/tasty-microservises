package tasty.recomendacao;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.ws.rs.ProcessingException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.doThrow;

@QuarkusTest
class HealthTest {
    @InjectMock
    @RestClient
    TmdbClient tmdb;

    @Test
    void prontoComBancoETmdb() {
        given().get("/q/health/ready").then().statusCode(200)
                .body("status", is("UP"))
                .body("checks.find { it.name == 'TMDB' }.status", is("UP"))
                .body("checks.find { it.name.contains('Database') }.status", is("UP"));
        given().get("/q/health/live").then().statusCode(200).body("status", is("UP"));
    }

    @Test
    void tmdbForaDoArDeixaOServicoNaoPronto() {
        doThrow(new ProcessingException("Connection refused")).when(tmdb).autenticacao();

        given().get("/q/health/ready").then().statusCode(503)
                .body("status", is("DOWN"))
                .body("checks.find { it.name == 'TMDB' }.data.erro", is("ProcessingException"));
        given().get("/q/health/live").then().statusCode(200); // vivo: não precisa reiniciar por causa do TMDB
    }
}
