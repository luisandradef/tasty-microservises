package tasty.recomendacao;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.ServerErrorException;
import org.eclipse.microprofile.faulttolerance.CircuitBreaker;
import org.eclipse.microprofile.faulttolerance.Fallback;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.faulttolerance.exceptions.CircuitBreakerOpenException;
import org.eclipse.microprofile.faulttolerance.exceptions.TimeoutException;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.util.Optional;

/**
 * perfil-musical com tolerância a falhas. Vazio = indisponível (fora do ar, lento ou erro 5xx): quem chama
 * devolve títulos populares. Respostas 4xx (ex.: 403) significam que o serviço está de pé e seguem como erro.
 * Circuito: após 4 tentativas com metade indisponível, abre por 30 s e vai direto aos populares (sem esperar timeouts).
 * O timeout (3 s) fica abaixo do read-timeout do client (5 s) para ser ele quem corta uma resposta lenta.
 */
@ApplicationScoped
public class PerfilRemoto {
    private static final Logger LOG = Logger.getLogger(PerfilRemoto.class);

    @Inject
    @RestClient
    PerfilClient client;

    @Timeout(3000)
    @Retry(maxRetries = 1, delay = 500,
            retryOn = {ProcessingException.class, TimeoutException.class, ServerErrorException.class})
    @CircuitBreaker(requestVolumeThreshold = 4, failureRatio = 0.5, delay = 30000,
            failOn = {ProcessingException.class, TimeoutException.class, ServerErrorException.class})
    @Fallback(fallbackMethod = "indisponivel", applyOn = {ProcessingException.class, TimeoutException.class,
            ServerErrorException.class, CircuitBreakerOpenException.class})
    public Optional<PerfilClient.Perfil> perfil(long usuarioId) {
        return Optional.of(client.perfil(usuarioId));
    }

    Optional<PerfilClient.Perfil> indisponivel(long usuarioId) {
        LOG.warnf("perfil-musical indisponível para o usuário %d: devolvendo títulos populares", usuarioId);
        return Optional.empty();
    }
}
