package tasty.perfil;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.panache.common.Sort;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;
import org.jboss.logging.MDC;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Tenta de novo os artistas salvos sem gêneros porque o MusicBrainz falhou no cadastro (enriquecimentoPendente).
 * Artista que o MusicBrainz simplesmente não conhece não é pendente: não adianta repetir.
 * O limite de 1 req/s continua valendo, porque as chamadas passam pelo mesmo client.
 */
@ApplicationScoped
public class Reenriquecimento {
    /** Por execução: com 2 chamadas por artista a 1 req/s, um lote leva cerca de 40 s. */
    static final int LOTE = 20;

    private static final Logger LOG = Logger.getLogger(Reenriquecimento.class);

    record Pendente(Long id, String nome) {}

    @Inject
    MusicBrainz musicBrainz;

    @Scheduled(every = "${tasty.reenriquecimento.intervalo}", delayed = "${tasty.reenriquecimento.intervalo}",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void agendado() {
        MDC.put(CorrelationId.MDC_CHAVE, "reenriquecimento-" + UUID.randomUUID()); // fora de requisição: um ID por execução
        try {
            reenriquecer();
        } finally {
            MDC.remove(CorrelationId.MDC_CHAVE);
        }
    }

    /** Devolve quantos artistas foram enriquecidos. */
    int reenriquecer() {
        List<Pendente> pendentes = QuarkusTransaction.requiringNew().call(() -> ArtistaFavorito
                .<ArtistaFavorito>find("enriquecimentoPendente", Sort.by("id"), true)
                .page(0, LOTE).list().stream()
                .map(a -> new Pendente(a.id, a.nome))
                .toList());
        int enriquecidos = 0;
        for (Pendente p : pendentes) {
            MusicBrainz.Resultado r = musicBrainz.buscarGeneros(p.nome()); // fora da transação: leva segundos
            if (r.falhou()) {
                LOG.infof("MusicBrainz ainda indisponível: reenriquecimento adiado (%d pendentes no lote)", pendentes.size());
                break;
            }
            QuarkusTransaction.requiringNew().run(() -> {
                ArtistaFavorito a = ArtistaFavorito.findById(p.id());
                if (a != null) { // o usuário pode ter removido o artista nesse meio-tempo
                    a.aplicar(r);
                    a.perfil.atualizadoEm = Instant.now();
                }
            });
            enriquecidos++;
        }
        return enriquecidos;
    }
}
