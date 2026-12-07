package tasty.recomendacao;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import org.jboss.logging.Logger;
import org.jboss.logging.MDC;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Correlation ID: usa o header X-Correlation-ID recebido ou gera um; guarda no MDC (entra em toda linha de log
 * da requisição), devolve na resposta e registra uma linha por requisição. Propagar repassa o ID ao perfil-musical.
 */
public class CorrelationId {
    public static final String HEADER = "X-Correlation-ID";
    public static final String MDC_CHAVE = "correlationId";
    /** Valor vindo de fora vai para o log: só aceita caracteres seguros, senão gera outro. */
    private static final Pattern VALIDO = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final Logger LOG = Logger.getLogger(CorrelationId.class);

    @ServerRequestFilter
    public void entrada(ContainerRequestContext req) {
        String id = req.getHeaderString(HEADER);
        MDC.put(MDC_CHAVE, id != null && VALIDO.matcher(id).matches() ? id : UUID.randomUUID().toString());
        req.setProperty("inicio", System.nanoTime());
    }

    @ServerResponseFilter
    public void saida(ContainerRequestContext req, ContainerResponseContext res) {
        Object id = MDC.get(MDC_CHAVE);
        if (id != null) {
            res.getHeaders().putSingle(HEADER, id);
        }
        Object inicio = req.getProperty("inicio");
        long ms = inicio == null ? -1 : (System.nanoTime() - (long) inicio) / 1_000_000;
        LOG.infof("%s %s -> %d (%d ms)", req.getMethod(), req.getUriInfo().getPath(), res.getStatus(), ms);
    }

    /** Registrado só no PerfilClient: o ID não vai para serviços externos (TMDB). */
    public static class Propagar implements ClientRequestFilter {
        @Override
        public void filter(ClientRequestContext ctx) {
            Object id = MDC.get(MDC_CHAVE);
            if (id != null) {
                ctx.getHeaders().putSingle(HEADER, id);
            }
        }
    }
}
