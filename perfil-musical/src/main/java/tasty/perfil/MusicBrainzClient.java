package tasty.perfil;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.quarkus.rest.client.reactive.ClientExceptionMapper;
import io.quarkus.rest.client.reactive.ClientQueryParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.ServiceUnavailableException;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.annotation.RegisterProvider;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.util.List;

@RegisterRestClient(configKey = "musicbrainz")
@RegisterProvider(LimiteMusicBrainz.class)
@ClientHeaderParam(name = "User-Agent", value = "${musicbrainz.user-agent}")
@ClientQueryParam(name = "fmt", value = "json")
public interface MusicBrainzClient {
    record Busca(List<Artista> artists) {}
    record Artista(String id, String name, Integer score, String country, Area area, List<Voto> genres, List<Voto> tags) {}
    record Area(@JsonProperty("iso-3166-1-codes") List<String> paises) {}
    /** Gênero ou tag com a contagem de votos da comunidade. */
    record Voto(String name, Integer count) {}

    @GET
    @Path("/artist")
    @Retry(retryOn = ServiceUnavailableException.class, maxRetries = 2, delay = 2000, jitter = 0)
    @Timeout(10000) // por tentativa, incluindo a espera do limite de 1 req/s
    Busca buscar(@QueryParam("query") String nome, @QueryParam("limit") int limit);

    @GET
    @Path("/artist/{mbid}")
    @Retry(retryOn = ServiceUnavailableException.class, maxRetries = 2, delay = 2000, jitter = 0)
    @Timeout(10000) // por tentativa, incluindo a espera do limite de 1 req/s
    Artista artista(@PathParam("mbid") String mbid, @QueryParam("inc") String inc);

    /** 503 = MusicBrainz sobrecarregado ou limitando a taxa: o único erro que vale repetir. */
    @ClientExceptionMapper
    static RuntimeException indisponivel(Response r) {
        return r.getStatus() == 503 ? new ServiceUnavailableException(r) : null;
    }
}
