package tasty.perfil;

import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Tag(name = "Gêneros musicais", description = "Os 25 gêneros que podem entrar no perfil.")
@Path("/generos")
@PermitAll
public class GeneroResource {
    @Operation(summary = "Lista os gêneros musicais com seus ids")
    @GET
    public List<GeneroMusical> listar() {
        return GeneroMusical.listAll(Sort.by("nome"));
    }
}
