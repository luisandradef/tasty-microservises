package tasty.recomendacao;

import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** Lista "quero assistir" do usuário logado. Título na lista não é recomendado de novo (seção 4.5). */
@Tag(name = "Quero assistir", description = "Lista \"quero assistir\" do usuário logado. Título na lista não volta nas recomendações.")
@Path("/lista-assistir")
@RolesAllowed({"USER", "ADMIN"})
public class ListaAssistirResource {
    public record Novo(@NotNull Long tituloId) {}

    @Inject
    JsonWebToken jwt;

    @Operation(summary = "Adiciona um título à lista")
    @POST
    @Transactional
    public Response adicionar(@Valid @NotNull Novo novo) {
        long usuarioId = Acesso.usuario(jwt);
        Titulo titulo = Titulo.findById(novo.tituloId());
        if (titulo == null) {
            throw new NotFoundException("Título não encontrado");
        }
        if (ItemListaAssistir.count("usuarioId = ?1 and titulo = ?2", usuarioId, titulo) > 0) {
            throw new ClientErrorException("Título já está na lista", Response.Status.CONFLICT);
        }
        ItemListaAssistir item = new ItemListaAssistir();
        item.usuarioId = usuarioId;
        item.titulo = titulo;
        item.persist();
        return Response.status(Response.Status.CREATED).entity(item).build();
    }

    @Operation(summary = "Mostra a lista do usuário logado")
    @GET
    public List<ItemListaAssistir> listar() {
        return ItemListaAssistir.list("usuarioId", Sort.descending("adicionadoEm"), Acesso.usuario(jwt));
    }

    @Operation(summary = "Remove um título da lista")
    @DELETE
    @Path("/{id}")
    @Transactional
    public void remover(@PathParam("id") long id) {
        ItemListaAssistir item = ItemListaAssistir.findById(id);
        if (item == null) {
            throw new NotFoundException();
        }
        Acesso.exigirDonoOuAdmin(jwt, item.usuarioId);
        item.delete();
    }
}
