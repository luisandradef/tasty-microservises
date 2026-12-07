package tasty.perfil;

import io.quarkus.elytron.security.common.BcryptUtil;
import io.smallrye.jwt.build.Jwt;
import jakarta.annotation.security.PermitAll;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Tag(name = "Autenticação", description = "Cadastro e login. Não exige token.")
@Path("/auth")
@PermitAll
public class AuthResource {
    public record Registro(@NotBlank String nome, @NotBlank @Email String email, @NotBlank @Size(min = 6) String senha) {}
    public record Login(@NotBlank String email, @NotBlank String senha) {}
    public record Token(String token) {}

    @Operation(summary = "Cadastra um usuário (papel USER)")
    @POST
    @Path("/registro")
    @Transactional
    public Response registrar(@Valid @NotNull Registro r) {
        String email = r.email().toLowerCase();
        if (Usuario.count("email", email) > 0) {
            throw new ClientErrorException("E-mail já cadastrado", Response.Status.CONFLICT);
        }
        return Response.status(Response.Status.CREATED).entity(Usuario.criar(r.nome(), email, r.senha(), Usuario.Role.USER)).build();
    }

    @Operation(summary = "Faz login e devolve o JWT (vale 1 hora)")
    @POST
    @Path("/login")
    public Token login(@Valid @NotNull Login l) {
        Usuario u = Usuario.find("email", l.email().toLowerCase()).firstResult();
        if (u == null || !BcryptUtil.matches(l.senha(), u.senhaHash)) {
            throw new NotAuthorizedException("Bearer");
        }
        return new Token(Jwt.issuer("tasty")
                .subject(u.id.toString())
                .upn(u.email)
                .groups(u.role.name())
                .sign());
    }
}
