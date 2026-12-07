package tasty.perfil;

import io.quarkus.elytron.security.common.BcryptUtil;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Tag(name = "Usuários", description = "Dados da conta. USER acessa só a própria; ADMIN qualquer uma.")
@Path("/usuarios/{id}")
@RolesAllowed({"USER", "ADMIN"})
public class UsuarioResource {
    /** senha é opcional: ausente mantém a atual. */
    public record Atualizacao(@NotBlank String nome, @NotBlank @Email String email, @Size(min = 6) String senha) {}

    @Inject
    JsonWebToken jwt;

    private Usuario usuario(Long id) {
        Acesso.exigirDonoOuAdmin(jwt, id);
        return Usuario.<Usuario>findByIdOptional(id).orElseThrow(NotFoundException::new);
    }

    @Operation(summary = "Mostra os dados do usuário")
    @GET
    public Usuario buscar(@PathParam("id") Long id) {
        return usuario(id);
    }

    @Operation(summary = "Atualiza nome, e-mail e senha (senha ausente mantém a atual)")
    @PUT
    @Transactional
    public Usuario atualizar(@PathParam("id") Long id, @Valid @NotNull Atualizacao a) {
        Usuario u = usuario(id);
        String email = a.email().toLowerCase();
        if (Usuario.count("email = ?1 and id <> ?2", email, id) > 0) {
            throw new ClientErrorException("E-mail já cadastrado", Response.Status.CONFLICT);
        }
        u.nome = a.nome();
        u.email = email;
        if (a.senha() != null) {
            u.senhaHash = BcryptUtil.bcryptHash(a.senha());
        }
        return u;
    }

    @Operation(summary = "Exclui o usuário")
    @DELETE
    @Transactional
    public void excluir(@PathParam("id") Long id) {
        usuario(id).delete();
    }
}
