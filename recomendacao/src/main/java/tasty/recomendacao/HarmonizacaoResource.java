package tasty.recomendacao;

import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.RolesAllowed;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;

import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** Regras de harmonização (seção 4.3). */
@Tag(name = "Harmonização", description = "Regras que ligam gênero musical a gênero de filme/série com um peso. Só ADMIN.")
@Path("/harmonizacoes")
@RolesAllowed("ADMIN")
public class HarmonizacaoResource {
    public record Regra(@NotBlank String generoMusical, @NotBlank String generoTmdb,
                        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("1") Double peso) {}

    @Operation(summary = "Lista as regras de harmonização")
    @GET
    public List<Harmonizacao> listar() {
        return Harmonizacao.listAll(Sort.by("generoMusical").and("generoTmdb"));
    }

    @Operation(summary = "Cria uma regra")
    @POST
    @Transactional
    public Response criar(@Valid @NotNull Regra regra) {
        Harmonizacao h = new Harmonizacao();
        preencher(h, regra);
        h.persist();
        return Response.status(Response.Status.CREATED).entity(h).build();
    }

    @Operation(summary = "Edita uma regra")
    @PUT
    @Path("/{id}")
    @Transactional
    public Harmonizacao editar(@PathParam("id") long id, @Valid @NotNull Regra regra) {
        Harmonizacao h = buscar(id);
        preencher(h, regra);
        return h;
    }

    @Operation(summary = "Remove uma regra")
    @DELETE
    @Path("/{id}")
    @Transactional
    public void remover(@PathParam("id") long id) {
        buscar(id).delete();
    }

    static Harmonizacao buscar(long id) {
        Harmonizacao h = Harmonizacao.findById(id);
        if (h == null) {
            throw new NotFoundException("Regra não encontrada");
        }
        return h;
    }

    static void preencher(Harmonizacao h, Regra regra) {
        String musical = regra.generoMusical().strip();
        String tmdb = regra.generoTmdb().strip();
        if (!Seed.GENEROS_MUSICAIS.contains(musical)) {
            throw new BadRequestException("Gênero musical desconhecido: " + musical);
        }
        if (!GenerosTmdb.existe(tmdb)) {
            throw new BadRequestException("Gênero do TMDB desconhecido: " + tmdb);
        }
        Harmonizacao outra = Harmonizacao.find("generoMusical = ?1 and generoTmdb = ?2", musical, tmdb).firstResult();
        if (outra != null && !outra.id.equals(h.id)) {
            throw new ClientErrorException("Já existe regra " + musical + " → " + tmdb, Response.Status.CONFLICT);
        }
        h.generoMusical = musical;
        h.generoTmdb = tmdb;
        h.peso = regra.peso();
    }
}
