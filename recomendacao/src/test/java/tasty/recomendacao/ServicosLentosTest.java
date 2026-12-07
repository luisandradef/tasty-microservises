package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.WithTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.jwt.Claim;
import io.quarkus.test.security.jwt.JwtSecurity;
import io.smallrye.faulttolerance.api.CircuitBreakerMaintenance;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static tasty.recomendacao.FakeServicos.recebidas;
import static tasty.recomendacao.FakeServicos.recebidasEm;
import static tasty.recomendacao.FakeServicos.responder;

/**
 * @Timeout com respostas lentas de verdade (servidor HTTP falso, sem mocks). Os atrasos ficam entre o @Timeout e o
 * read-timeout do client (5 s): se o @Timeout não agisse, a resposta lenta chegaria e o teste falharia.
 */
@QuarkusTest
@WithTestResource(FakeServicos.class)
@TestSecurity(user = "601", roles = "USER")
@JwtSecurity(claims = @Claim(key = "sub", value = "601"))
class ServicosLentosTest {
    static final String PERFIL = "{\"generos\":[{\"nome\":\"Rock\"}],\"artistas\":[]}";
    static final String UM_FILME = "{\"results\":[{\"id\":910001,\"title\":\"Do TMDB\",\"vote_average\":7.0,\"genre_ids\":[27]}]}";
    static final String VAZIO = "{\"results\":[]}";

    @Inject
    CircuitBreakerMaintenance circuitos;

    @BeforeEach
    @AfterEach
    void limpar() {
        FakeServicos.limpar();
        circuitos.resetAll();
    }

    @Test
    void tmdbLentoCaiNoCacheDepoisDoTimeout() {
        responder("/tmdb/search", 4700, UM_FILME); // @Timeout do TMDB: 4 s
        QuarkusTransaction.requiringNew().run(() -> TituloResource.gravar(Titulo.Tipo.FILME,
                new TmdbClient.Item(910002, null, "Lentidão no cache", null, null, null, 6.0, List.of(18), null)));

        long inicio = System.currentTimeMillis();
        given().queryParam("busca", "lentidão").get("/titulos").then().statusCode(200)
                .body("nome", contains("Lentidão no cache"));
        long ms = System.currentTimeMillis() - inicio;

        assertEquals(2, recebidasEm("/tmdb/search")); // 1 tentativa + 1 repetição, cada uma cortada em 4 s
        assertTrue(ms >= 8000 && ms < 9400, ms + " ms");
    }

    @Test
    void perfilLentoDevolvePopularesDepoisDoTimeout() {
        responder("/perfil", 4000, PERFIL); // @Timeout do perfil: 3 s
        responder("/tmdb/discover", 0, UM_FILME);

        long inicio = System.currentTimeMillis();
        given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("aviso", notNullValue())
                .body("filmes.titulo.nome", contains("Do TMDB"));
        long ms = System.currentTimeMillis() - inicio;

        assertEquals(2, recebidasEm("/perfil"));
        assertTrue(ms >= 6000 && ms < 7900, ms + " ms");
    }

    @Test
    void correlationIdVaiParaOPerfilMusicalMasNaoParaOTmdb() {
        responder("/perfil", 0, PERFIL);
        responder("/tmdb/discover", 0, VAZIO);

        given().header(CorrelationId.HEADER, "demo-123").post("/recomendacoes/gerar").then().statusCode(200)
                .header(CorrelationId.HEADER, "demo-123")
                .body("aviso", nullValue());

        List<FakeServicos.Requisicao> perfil = recebidas.stream().filter(r -> r.caminho().startsWith("/perfil")).toList();
        assertEquals(List.of(new FakeServicos.Requisicao("/perfil/perfis/601", "demo-123")), perfil);
        assertTrue(recebidasEm("/tmdb") > 0);
        recebidas.stream().filter(r -> r.caminho().startsWith("/tmdb")).forEach(r -> assertNull(r.correlationId()));
    }

    @Test
    void correlationIdGeradoQuandoNaoVemOuEInvalido() {
        String gerado = given().get("/recomendacoes/601").then().statusCode(200)
                .extract().header(CorrelationId.HEADER);
        assertTrue(gerado.matches("[0-9a-f-]{36}"), gerado);

        String trocado = given().header(CorrelationId.HEADER, "x\" injetado").get("/recomendacoes/601").then()
                .extract().header(CorrelationId.HEADER);
        assertNotEquals("x\" injetado", trocado);
        assertTrue(trocado.matches("[0-9a-f-]{36}"), trocado);
    }
}
