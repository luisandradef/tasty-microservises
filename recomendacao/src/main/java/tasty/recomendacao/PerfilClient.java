package tasty.recomendacao;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.ServerErrorException;
import jakarta.ws.rs.core.Response;
import io.quarkus.rest.client.reactive.ClientExceptionMapper;
import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.annotation.RegisterProvider;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import java.util.List;

/** Perfil musical do usuário. O header Authorization (JWT do usuário) é repassado: ver propagateHeaders no application.properties. */
@RegisterRestClient(configKey = "perfil")
@RegisterClientHeaders
@RegisterProvider(CorrelationId.Propagar.class)
@Path("/perfis")
public interface PerfilClient {
    record Perfil(List<Genero> generos, List<Artista> artistas) {}

    record Genero(String nome) {}

    record Artista(String nome, String nomeEncontrado, List<Genero> generos) {}

    @GET
    @Path("/{id}")
    Perfil perfil(@PathParam("id") long id);

    /** 5xx = perfil-musical com problema (PerfilRemoto cai no fallback); 4xx segue o tratamento padrão. */
    @ClientExceptionMapper
    static RuntimeException erro(Response r) {
        return r.getStatus() >= 500 ? new ServerErrorException("perfil-musical respondeu " + r.getStatus(), r.getStatus()) : null;
    }
}
