package tasty.recomendacao;

import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.time.Instant;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

/** As avaliações alimentam o fator(g) da seção 4.4 na próxima geração (ver Afinidade.fatores). */
@Tag(name = "Avaliações", description = "Curtiu ou não curtiu: ajusta o peso dos gêneros na próxima geração de recomendações.")
@Path("/avaliacoes")
@RolesAllowed({"USER", "ADMIN"})
public class AvaliacaoResource {
    public record Nova(@NotNull Long tituloId, @NotNull Boolean curtiu, @Size(max = 1000) String comentario) {}

    @Inject
    JsonWebToken jwt;

    @Operation(summary = "Avalia um título do catálogo (avaliar de novo substitui a avaliação)")
    @POST
    @Transactional
    public Response avaliar(@Valid @NotNull Nova nova) {
        long usuarioId = Acesso.usuario(jwt);
        Titulo titulo = Titulo.findById(nova.tituloId());
        if (titulo == null) {
            throw new NotFoundException("Título não encontrado");
        }
        Avaliacao a = Avaliacao.find("usuarioId = ?1 and titulo = ?2", usuarioId, titulo).firstResult();
        boolean criada = a == null;
        if (criada) {
            a = new Avaliacao();
            a.usuarioId = usuarioId;
            a.titulo = titulo;
        }
        a.curtiu = nova.curtiu();
        a.comentario = nova.comentario();
        a.criadaEm = Instant.now();
        a.persist();
        return Response.status(criada ? Response.Status.CREATED : Response.Status.OK).entity(a).build();
    }

    @Operation(summary = "Lista as avaliações de um usuário")
    @GET
    @Path("/{usuario}")
    public List<Avaliacao> listar(@PathParam("usuario") long usuario) {
        Acesso.exigirDonoOuAdmin(jwt, usuario);
        return Avaliacao.list("usuarioId", Sort.descending("criadaEm"), usuario);
    }
}
