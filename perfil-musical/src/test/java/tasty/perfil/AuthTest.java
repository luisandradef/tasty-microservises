package tasty.perfil;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
class AuthTest {
    static final String SENHA = "segredo1";

    static String novoEmail() {
        return UUID.randomUUID() + "@teste.com";
    }

    static long registrar(String email) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("nome", "Ana", "email", email, "senha", SENHA))
                .post("/auth/registro")
                .then().statusCode(201).body("senhaHash", nullValue()).body("role", is("USER"))
                .extract().jsonPath().getLong("id");
    }

    static String login(String email, String senha) {
        return given().contentType(ContentType.JSON)
                .body(Map.of("email", email, "senha", senha))
                .post("/auth/login")
                .then().statusCode(200).extract().path("token");
    }

    @Test
    void registroELoginRetornamJwtValido() {
        String email = novoEmail();
        long id = registrar(email);
        String token = login(email, SENHA);
        assertEquals(3, token.split("\\.").length);
        given().auth().oauth2(token).get("/usuarios/" + id)
                .then().statusCode(200).body("email", is(email));
    }

    @Test
    void senhaGuardadaComBcrypt() {
        String email = novoEmail();
        registrar(email);
        String hash = QuarkusTransaction.requiringNew().call(
                () -> Usuario.<Usuario>find("email", email).firstResult().senhaHash);
        assertTrue(hash.startsWith("$2"), hash);
    }

    @Test
    void registroDuplicadoEInvalido() {
        String email = novoEmail();
        registrar(email);
        given().contentType(ContentType.JSON).body(Map.of("nome", "Ana", "email", email, "senha", SENHA))
                .post("/auth/registro").then().statusCode(409);
        given().contentType(ContentType.JSON).body(Map.of("nome", "Ana", "email", "nao-e-email", "senha", "123"))
                .post("/auth/registro").then().statusCode(400);
    }

    @Test
    void loginComSenhaErradaRetorna401() {
        String email = novoEmail();
        registrar(email);
        given().contentType(ContentType.JSON).body(Map.of("email", email, "senha", "errada"))
                .post("/auth/login").then().statusCode(401);
    }

    @Test
    void semTokenAcessoNegado() {
        given().get("/usuarios/1").then().statusCode(401);
        given().get("/perfis/1").then().statusCode(401);
    }

    @Test
    void userNaoAcessaDadosDeOutroSoAdmin() {
        String emailA = novoEmail();
        registrar(emailA);
        long idB = registrar(novoEmail());
        String tokenUser = login(emailA, SENHA);
        String tokenAdmin = login("admin@tasty.local", "admin123");

        given().auth().oauth2(tokenUser).get("/usuarios/" + idB).then().statusCode(403);
        given().auth().oauth2(tokenUser).get("/perfis/" + idB).then().statusCode(403);
        given().auth().oauth2(tokenUser).delete("/usuarios/" + idB).then().statusCode(403);
        given().auth().oauth2(tokenAdmin).get("/usuarios/" + idB).then().statusCode(200);
    }
}
