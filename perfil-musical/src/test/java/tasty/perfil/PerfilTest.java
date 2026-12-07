package tasty.perfil;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
class PerfilTest {
    @Test
    void seedTemOs25GenerosDoCsv() throws IOException {
        Set<String> csv = Files.readAllLines(Path.of("../docs/harmonizacao.csv")).stream()
                .skip(1).map(l -> l.split(",")[0]).collect(Collectors.toSet());
        List<String> nomes = given().get("/generos").then().statusCode(200).extract().jsonPath().getList("nome");
        assertEquals(25, nomes.size());
        assertEquals(csv, Set.copyOf(nomes));
    }

    @Test
    void adicionaERemoveGeneroDoProprioPerfil() {
        String email = AuthTest.novoEmail();
        long id = AuthTest.registrar(email);
        String token = AuthTest.login(email, AuthTest.SENHA);
        long rock = given().get("/generos").then().extract().jsonPath()
                .getLong("find { it.nome == 'Rock' }.id");
        long pop = given().get("/generos").then().extract().jsonPath()
                .getLong("find { it.nome == 'Pop' }.id");

        given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("generoIds", List.of(rock, pop, rock)))
                .post("/perfis/" + id + "/generos")
                .then().statusCode(200).body("id", is((int) id)).body("generos.nome", containsInAnyOrder("Rock", "Pop"));
        given().auth().oauth2(token).delete("/perfis/" + id + "/generos/" + pop).then().statusCode(204);
        given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("generoIds", List.of(pop, 999999)))
                .post("/perfis/" + id + "/generos").then().statusCode(404);
        given().auth().oauth2(token).contentType(ContentType.JSON).body(Map.of("generoIds", List.of()))
                .post("/perfis/" + id + "/generos").then().statusCode(400);
        given().auth().oauth2(token).get("/perfis/" + id).then().body("generos.nome", contains("Rock"));
        given().auth().oauth2(token).delete("/perfis/" + id + "/generos/" + rock).then().statusCode(204);
        given().auth().oauth2(token).get("/perfis/" + id).then().statusCode(200).body("generos", empty());
    }
}
