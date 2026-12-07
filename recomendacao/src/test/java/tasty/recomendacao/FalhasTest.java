package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.jwt.Claim;
import io.quarkus.test.security.jwt.JwtSecurity;
import io.smallrye.faulttolerance.api.CircuitBreakerMaintenance;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.ServerErrorException;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Fallbacks com o perfil-musical e o TMDB simulados fora do ar. */
@QuarkusTest
@TestSecurity(user = "501", roles = "USER")
@JwtSecurity(claims = @Claim(key = "sub", value = "501"))
class FalhasTest {
    static final ProcessingException FORA_DO_AR = new ProcessingException("Connection refused");

    @InjectMock
    @RestClient
    PerfilClient perfil;

    @InjectMock
    @RestClient
    TmdbClient tmdb;

    @Inject
    CircuitBreakerMaintenance circuitos;

    @BeforeEach
    @AfterEach
    void fecharCircuitos() {
        circuitos.resetAll(); // o estado do circuito vive no bean e passaria para os outros testes
    }

    static Titulo noCache(Titulo.Tipo tipo, int tmdbId, String nome, double nota, Integer... generos) {
        TmdbClient.Item i = new TmdbClient.Item(tmdbId, null, nome, nome, "Sinopse", null, nota, List.of(generos), null);
        return QuarkusTransaction.requiringNew().call(() -> TituloResource.gravar(tipo, i));
    }

    // perfil-musical indisponível → títulos populares

    @Test
    void perfilForaDoArDevolvePopularesDoTmdb() {
        when(perfil.perfil(anyLong())).thenThrow(FORA_DO_AR);
        when(tmdb.descobrirFilmes(isNull(), eq(200), anyInt())).thenReturn(new TmdbClient.Pagina(List.of(
                RecomendacaoTest.filme(550, "Clube da Luta", 18), RecomendacaoTest.filme(680, "Pulp Fiction", 80))));
        when(tmdb.descobrirSeries(isNull(), eq(200), anyInt())).thenReturn(new TmdbClient.Pagina(List.of(
                RecomendacaoTest.serie(900006, "Série popular", 18, 80))));

        given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("aviso", containsString("títulos populares"))
                .body("filmes.titulo.nome", contains("Clube da Luta", "Pulp Fiction"))
                .body("filmes.score", everyItem(is(0)))
                .body("filmes.nivel", everyItem(is("EXPLORAR")))
                .body("series.titulo.nome", contains("Série popular"));

        verify(perfil, times(2)).perfil(501L); // 1 tentativa + 1 repetição
        verify(tmdb).descobrirFilmes(null, 200, 1); // sem filtro de gênero = populares
        assertEquals(0L, (long) QuarkusTransaction.requiringNew().call(() -> Recomendacao.count("usuarioId", 501L)));
    }

    @Test
    void circuitoDoPerfilAbreEParaDeChamarOPerfilMusical() {
        when(perfil.perfil(anyLong())).thenThrow(FORA_DO_AR);
        when(tmdb.descobrirFilmes(any(), anyInt(), anyInt())).thenReturn(new TmdbClient.Pagina(List.of()));
        when(tmdb.descobrirSeries(any(), anyInt(), anyInt())).thenReturn(new TmdbClient.Pagina(List.of()));

        for (int i = 0; i < 4; i++) {
            given().post("/recomendacoes/gerar").then().statusCode(200).body("aviso", notNullValue());
        }
        // as 2 primeiras gerações fazem 4 tentativas com falha: o circuito abre e as outras vão direto aos populares
        verify(perfil, times(4)).perfil(501L);
    }

    @Test
    void respostas4xxDoPerfilNaoAbremOCircuito() {
        when(perfil.perfil(anyLong())).thenThrow(new WebApplicationException(403));

        for (int i = 0; i < 5; i++) {
            given().post("/recomendacoes/gerar").then().statusCode(403);
        }
        verify(perfil, times(5)).perfil(501L);
    }

    @Test
    void perfilComErro5xxTambemDevolvePopulares() {
        when(perfil.perfil(anyLong())).thenThrow(new ServerErrorException(503));
        when(tmdb.descobrirFilmes(any(), anyInt(), anyInt())).thenReturn(new TmdbClient.Pagina(List.of()));
        when(tmdb.descobrirSeries(any(), anyInt(), anyInt())).thenReturn(new TmdbClient.Pagina(List.of()));

        given().post("/recomendacoes/gerar").then().statusCode(200).body("aviso", notNullValue());
    }

    @Test
    void perfilRespondendo403NaoEIndisponibilidade() {
        when(perfil.perfil(anyLong())).thenThrow(new WebApplicationException(403));

        given().post("/recomendacoes/gerar").then().statusCode(403);
        verify(perfil, times(1)).perfil(501L);
        verifyNoInteractions(tmdb);
    }

    @Test
    void perfilETmdbForaDoArUsamOCache() {
        when(perfil.perfil(anyLong())).thenThrow(FORA_DO_AR);
        when(tmdb.descobrirFilmes(any(), anyInt(), anyInt())).thenThrow(FORA_DO_AR);
        when(tmdb.descobrirSeries(any(), anyInt(), anyInt())).thenThrow(FORA_DO_AR);
        noCache(Titulo.Tipo.FILME, 900001, "Filme mais bem avaliado do cache", 9.99, 18);
        noCache(Titulo.Tipo.SERIE, 900001, "Série mais bem avaliada do cache", 9.99, 18);

        given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("aviso", notNullValue())
                .body("filmes[0].titulo.nome", is("Filme mais bem avaliado do cache"))
                .body("series[0].titulo.nome", is("Série mais bem avaliada do cache"));
    }

    // TMDB falhou → cache local de Titulo

    @Test
    void tmdbForaDoArRecomendaComOCache() {
        RecomendacaoTest.simular(perfil, tmdb);
        when(tmdb.descobrirFilmes(any(), anyInt(), anyInt())).thenThrow(FORA_DO_AR);
        when(tmdb.descobrirSeries(any(), anyInt(), anyInt())).thenThrow(FORA_DO_AR);
        noCache(Titulo.Tipo.FILME, 348, "Alien", 7.5, 27, 878);
        noCache(Titulo.Tipo.FILME, 900002, "Só comédia", 9.99, 35); // fora dos gêneros do discover: não entra
        noCache(Titulo.Tipo.SERIE, 66732, "Stranger Things", 8.0, 10765, 18, 9648);

        given().post("/recomendacoes/gerar").then().statusCode(200)
                .body("aviso", nullValue())
                .body("filmes[0].titulo.nome", is("Alien"))
                .body("filmes[0].score", is(100))
                .body("filmes.titulo.nome", not(hasItem("Só comédia")))
                .body("series.titulo.nome", hasItem("Stranger Things"));
    }

    @Test
    void tmdbForaDoArBuscaNoCache() {
        when(tmdb.buscar(anyString())).thenThrow(FORA_DO_AR);
        noCache(Titulo.Tipo.FILME, 900003, "Fallback da Busca", 7.0, 18);

        given().queryParam("busca", "FALLBACK da").get("/titulos").then().statusCode(200)
                .body("nome", contains("Fallback da Busca"));
    }

    @Test
    void tmdbForaDoArNoDetalheUsaOCacheOu503() {
        when(tmdb.filme(anyInt())).thenThrow(FORA_DO_AR);
        noCache(Titulo.Tipo.FILME, 900004, "Detalhe no cache", 7.0, 18);

        given().queryParam("tipo", "FILME").get("/titulos/900004").then().statusCode(200);
        given().queryParam("tipo", "FILME").get("/titulos/900005").then().statusCode(503);
    }

    @Test
    void circuitoAbreEParaDeChamarOTmdb() {
        when(tmdb.buscar(anyString())).thenThrow(FORA_DO_AR);

        for (int i = 0; i < 4; i++) {
            given().queryParam("busca", "circuito").get("/titulos").then().statusCode(200);
        }
        // as 2 primeiras buscas fazem 4 tentativas, todas com falha: o circuito abre e as outras nem chamam o TMDB
        verify(tmdb, times(4)).buscar("circuito");
    }
}
