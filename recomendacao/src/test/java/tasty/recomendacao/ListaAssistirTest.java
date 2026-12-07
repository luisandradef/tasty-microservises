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

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

@QuarkusTest
@TestSecurity(user = "401", roles = "USER")
@JwtSecurity(claims = @Claim(key = "sub", value = "401"))
class ListaAssistirTest {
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

    static long alien() {
        return QuarkusTransaction.requiringNew().call(
                () -> TituloResource.gravar(Titulo.Tipo.FILME, RecomendacaoTest.filme(348, "Alien", 27, 878)).id);
    }

    @Test
    void adicionarListarERemover() {
        long tituloId = alien();
        int itemId = given().contentType(ContentType.JSON).body(Map.of("tituloId", tituloId)).post("/lista-assistir")
                .then().statusCode(201).body("titulo.nome", is("Alien")).extract().path("id");
        given().contentType(ContentType.JSON).body(Map.of("tituloId", tituloId)).post("/lista-assistir")
                .then().statusCode(409);
        given().get("/lista-assistir").then().statusCode(200).body("titulo.nome", contains("Alien"));

        // na lista "quero assistir": não é recomendado
        given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("filmes.titulo.nome", not(hasItem("Alien")))
                .body("filmes[0].score", is(100));

        given().delete("/lista-assistir/" + itemId).then().statusCode(204);
        given().get("/lista-assistir").then().body("", empty());
        given().delete("/lista-assistir/" + itemId).then().statusCode(404);
    }

    @Test
    void naoMexeNaListaDeOutroUsuario() {
        long tituloId = alien();
        long deOutro = QuarkusTransaction.requiringNew().call(() -> {
            ItemListaAssistir item = new ItemListaAssistir();
            item.usuarioId = 402L;
            item.titulo = Titulo.findById(tituloId);
            item.persist();
            return item.id;
        });

        given().get("/lista-assistir").then().body("titulo.nome", not(hasItem("Alien")));
        given().delete("/lista-assistir/" + deOutro).then().statusCode(403);
        given().contentType(ContentType.JSON).body(Map.of("tituloId", 999999)).post("/lista-assistir").then().statusCode(404);
    }
}
