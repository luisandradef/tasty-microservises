package tasty.recomendacao;

import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;
import io.quarkus.rest.client.reactive.ClientExceptionMapper;
import io.quarkus.rest.client.reactive.ClientQueryParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.util.List;

@RegisterRestClient(configKey = "tmdb")
@ClientHeaderParam(name = "Authorization", value = "Bearer ${tmdb.token}")
@ClientQueryParam(name = "language", value = "pt-BR")
public interface TmdbClient {
    record Pagina(List<Item> results) {}

    /** Item de busca (genreIds) ou detalhe (genres). Filme usa title; série usa name. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Item(Integer id, String mediaType, String title, String name, String overview, String posterPath,
                Double voteAverage, List<Integer> genreIds, List<Genero> genres) {}

    record Genero(Integer id, String name) {}

    @GET
    @Path("/search/multi")
    Pagina buscar(@QueryParam("query") String busca);

    @GET
    @Path("/movie/{id}")
    Item filme(@PathParam("id") int id);

    @GET
    @Path("/tv/{id}")
    Item serie(@PathParam("id") int id);

    /** generos: ids separados por "|" (OU); ordenado por popularidade (padrão do TMDB). */
    @GET
    @Path("/discover/movie")
    Pagina descobrirFilmes(@QueryParam("with_genres") String generos, @QueryParam("vote_count.gte") int votosMinimos,
                           @QueryParam("page") int pagina);

    @GET
    @Path("/discover/tv")
    Pagina descobrirSeries(@QueryParam("with_genres") String generos, @QueryParam("vote_count.gte") int votosMinimos,
                           @QueryParam("page") int pagina);

    /** Só valida o token: usado pelo health check de readiness. */
    @GET
    @Path("/authentication")
    void autenticacao();

    @ClientExceptionMapper
    static RuntimeException naoEncontrado(Response r) {
        return r.getStatus() == 404 ? new NotFoundException("Título não encontrado no TMDB") : null;
    }
}
