package tasty.recomendacao;

import jakarta.ws.rs.ForbiddenException;
import org.eclipse.microprofile.jwt.JsonWebToken;

final class Acesso {
    private Acesso() {}

    /** Id do usuário logado (subject do JWT emitido pelo perfil-musical). */
    static long usuario(JsonWebToken jwt) {
        return Long.parseLong(jwt.getSubject());
    }

    static void exigirDonoOuAdmin(JsonWebToken jwt, long usuarioId) {
        if (!jwt.getGroups().contains("ADMIN") && !String.valueOf(usuarioId).equals(jwt.getSubject())) {
            throw new ForbiddenException();
        }
    }
}
