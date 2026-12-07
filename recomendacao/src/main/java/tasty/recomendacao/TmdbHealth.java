package tasty.recomendacao;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;
import org.eclipse.microprofile.rest.client.inject.RestClient;

/** Readiness: o TMDB responde e aceita o token. O banco tem o check automático do Quarkus. */
@Readiness
@ApplicationScoped
public class TmdbHealth implements HealthCheck {
    @Inject
    @RestClient
    TmdbClient tmdb;

    @Override
    public HealthCheckResponse call() {
        try {
            tmdb.autenticacao(); // shortcut: uma chamada ao TMDB por verificação; com sondas muito frequentes, guardar o resultado por alguns segundos
            return HealthCheckResponse.up("TMDB");
        } catch (RuntimeException e) {
            return HealthCheckResponse.named("TMDB").down().withData("erro", e.getClass().getSimpleName()).build();
        }
    }
}
