package tasty.recomendacao;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Startup
@ApplicationScoped
public class Seed {
    /** Cópia de docs/harmonizacao.csv (HarmonizacaoSeedTest confere que são idênticos). */
    static final String CSV = "/harmonizacao.csv";

    /** Os 25 gêneros musicais do CSV (os mesmos do seed do perfil-musical): uma regra nova precisa usar um deles. */
    static final Set<String> GENEROS_MUSICAIS = linhas().stream().map(c -> c[0]).collect(Collectors.toUnmodifiableSet());

    @PostConstruct
    void popular() {
        QuarkusTransaction.requiringNew().run(() -> {
            if (Harmonizacao.count() == 0) {
                importarHarmonizacoes();
            }
        });
    }

    // colunas: generoMusical,generoTmdb,tmdbGenreId,peso,proxy (o id e o proxy ficam em GenerosTmdb / no CSV)
    private void importarHarmonizacoes() {
        for (String[] c : linhas()) {
            Harmonizacao h = new Harmonizacao();
            h.generoMusical = c[0];
            h.generoTmdb = c[1];
            h.peso = Double.parseDouble(c[3]);
            h.persist();
        }
    }

    /** Linhas do CSV, sem o cabeçalho. */
    static List<String[]> linhas() {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                Seed.class.getResourceAsStream(CSV), StandardCharsets.UTF_8))) {
            in.readLine();
            return in.lines().filter(l -> !l.isBlank()).map(l -> l.strip().split(",")).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
