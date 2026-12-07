package tasty.perfil;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;

/** MusicBrainz bloqueia o IP acima de 1 req/s: espaça todas as requisições, inclusive as repetidas pelo @Retry. */
public class LimiteMusicBrainz implements ClientRequestFilter {
    // shortcut: limite por JVM, vale enquanto houver uma só réplica do perfil-musical.
    private static long proximaLiberacao;

    @Override
    public void filter(ClientRequestContext ctx) {
        aguardarVez();
    }

    static synchronized void aguardarVez() {
        long espera = proximaLiberacao - System.currentTimeMillis();
        if (espera > 0) {
            try {
                Thread.sleep(espera);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        proximaLiberacao = System.currentTimeMillis() + 1100; // folga: medido no servidor, 1000 ms podem virar 999
    }
}
