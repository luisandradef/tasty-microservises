package tasty.perfil;

import jakarta.ws.rs.ForbiddenException;
import org.eclipse.microprofile.jwt.JsonWebToken;

final class Acesso {
    private Acesso() {}

    static void exigirDonoOuAdmin(JsonWebToken jwt, Long id) {
        if (!jwt.getGroups().contains("ADMIN") && !String.valueOf(id).equals(jwt.getSubject())) {
            throw new ForbiddenException();
        }
    }
}
