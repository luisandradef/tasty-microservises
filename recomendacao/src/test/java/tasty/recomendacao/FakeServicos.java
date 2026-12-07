package tasty.recomendacao;

import com.sun.net.httpserver.HttpServer;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/** Servidor HTTP de verdade no lugar do TMDB (/tmdb) e do perfil-musical (/perfil), com atraso configurável. */
public class FakeServicos implements QuarkusTestResourceLifecycleManager {
    record Requisicao(String caminho, String correlationId) {}
    record Resposta(long atrasoMs, String corpo) {}

    static final List<Requisicao> recebidas = new CopyOnWriteArrayList<>();
    /** Prefixo do caminho → resposta. Sem resposta configurada: 500. */
    static final Map<String, Resposta> respostas = new ConcurrentHashMap<>();

    private HttpServer server;

    static void responder(String prefixo, long atrasoMs, String corpo) {
        respostas.put(prefixo, new Resposta(atrasoMs, corpo));
    }

    static void limpar() {
        recebidas.clear();
        respostas.clear();
    }

    static long recebidasEm(String prefixo) {
        return recebidas.stream().filter(r -> r.caminho().startsWith(prefixo)).count();
    }

    @Override
    public Map<String, String> start() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newCachedThreadPool()); // respostas lentas não seguram as outras
        server.createContext("/", ex -> {
            String caminho = ex.getRequestURI().getPath();
            recebidas.add(new Requisicao(caminho, ex.getRequestHeaders().getFirst(CorrelationId.HEADER)));
            Resposta r = respostas.entrySet().stream().filter(e -> caminho.startsWith(e.getKey()))
                    .map(Map.Entry::getValue).findFirst().orElse(null);
            try {
                Thread.sleep(r == null ? 0 : r.atrasoMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] corpo = (r == null ? "{}" : r.corpo()).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            try {
                ex.sendResponseHeaders(r == null ? 500 : 200, corpo.length);
                ex.getResponseBody().write(corpo);
            } catch (IOException ignorada) {
                // o cliente já desistiu (timeout): é justamente o caso testado
            }
            ex.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        return Map.of("quarkus.rest-client.tmdb.url", base + "/tmdb", "quarkus.rest-client.perfil.url", base + "/perfil");
    }

    @Override
    public void stop() {
        server.stop(0);
    }
}
