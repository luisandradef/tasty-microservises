package tasty.perfil;

import com.sun.net.httpserver.HttpServer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

/** Servidor HTTP local no lugar do MusicBrainz: exercita o Rest Client de verdade (User-Agent, @Retry, limite de taxa). */
public class FakeMusicBrainz implements QuarkusTestResourceLifecycleManager {
    record Requisicao(String uri, String userAgent, long instante) {}
    record Resposta(int status, String corpo) {}

    static final List<Requisicao> recebidas = new CopyOnWriteArrayList<>();
    static final Queue<Resposta> respostas = new ConcurrentLinkedQueue<>();

    private HttpServer server;

    static void responder(int status, String corpo) {
        respostas.add(new Resposta(status, corpo));
    }

    static void limpar() {
        recebidas.clear();
        respostas.clear();
    }

    @Override
    public Map<String, String> start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/", ex -> {
            recebidas.add(new Requisicao(ex.getRequestURI().toString(),
                    ex.getRequestHeaders().getFirst("User-Agent"), System.currentTimeMillis()));
            Resposta r = respostas.poll();
            byte[] corpo = (r == null ? "{}" : r.corpo()).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(r == null ? 500 : r.status(), corpo.length);
            ex.getResponseBody().write(corpo);
            ex.close();
        });
        server.start();
        return Map.of("quarkus.rest-client.musicbrainz.url", "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Override
    public void stop() {
        server.stop(0);
    }
}
