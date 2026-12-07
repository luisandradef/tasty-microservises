package tasty.perfil;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Map;

@Startup
@ApplicationScoped
public class Seed {
    // coluna generoMusical de docs/harmonizacao.csv -> nomes equivalentes no MusicBrainz (PerfilTest confere com o CSV).
    // Tabela aprovada a partir de consulta real a 75 artistas (3 por gênero).
    static final Map<String, List<String>> GENEROS = Map.ofEntries(
            Map.entry("Alternativo/Indie", List.of("alternative rock", "indie rock", "indie folk", "alternative pop", "britpop", "garage rock revival", "post-punk revival")),
            Map.entry("Axé", List.of("axé", "samba-reggae")),
            Map.entry("Blues", List.of("blues", "blues rock", "electric blues", "chicago blues", "delta blues", "country blues", "classic blues", "soul blues")),
            Map.entry("Clássica", List.of("classical", "baroque", "classical period", "romantic classical", "orchestral", "symphony", "concerto", "sonata", "classical crossover")),
            Map.entry("Country", List.of("country", "country pop", "contemporary country", "classic country", "outlaw country", "country rock", "country gospel", "americana", "bluegrass", "nashville sound")),
            Map.entry("Eletrônica", List.of("electronic", "electronica", "house", "french house", "electro house", "progressive house", "techno", "ambient techno", "acid techno", "idm", "big beat", "breakbeat", "drill and bass", "electro", "dance", "ambient")),
            Map.entry("Folk", List.of("folk", "folk rock", "contemporary folk", "indie folk", "chamber folk", "folk pop", "progressive folk", "celtic")),
            Map.entry("Forró", List.of("forró", "forró universitário", "baião")),
            Map.entry("Funk brasileiro", List.of("funk carioca", "funk ostentação")),
            Map.entry("Gospel", List.of("gospel", "contemporary gospel", "country gospel")),
            Map.entry("Heavy Metal", List.of("heavy metal", "metal", "thrash metal", "doom metal", "traditional doom metal", "nwobhm")),
            Map.entry("Jazz", List.of("jazz", "jazz fusion", "modal jazz", "cool jazz", "hard bop", "post-bop", "bebop", "free jazz", "avant-garde jazz", "spiritual jazz", "vocal jazz", "swing", "big band", "smooth jazz")),
            Map.entry("MPB", List.of("mpb", "tropicália", "bossa nova")),
            Map.entry("New Age", List.of("new age", "celtic new age")),
            Map.entry("Pagode", List.of("pagode")),
            Map.entry("Pop", List.of("pop", "dance-pop", "electropop", "synth-pop", "pop rock", "art pop", "teen pop", "latin pop", "europop")),
            Map.entry("Punk", List.of("punk", "punk rock", "pop punk", "post-punk", "dance-punk")),
            Map.entry("R&B/Soul", List.of("soul", "r&b", "contemporary r&b", "alternative r&b", "deep soul", "southern soul", "smooth soul", "pop soul", "progressive soul", "motown", "quiet storm", "funk")),
            Map.entry("Rap/Hip-hop", List.of("hip hop", "conscious hip hop", "hardcore hip hop", "west coast hip hop", "alternative hip hop", "jazz rap", "gangsta rap", "pop rap", "boom bap", "trap", "horrorcore")),
            Map.entry("Reggae", List.of("reggae", "roots reggae", "dub", "ska", "jamaican ska", "rocksteady", "reggae-pop")),
            Map.entry("Rock", List.of("rock", "hard rock", "classic rock", "psychedelic rock", "glam rock", "progressive rock", "art rock", "arena rock", "symphonic rock", "experimental rock", "garage rock", "rock and roll", "rockabilly")),
            Map.entry("Samba", List.of("samba", "samba-canção")),
            Map.entry("Sertanejo", List.of("sertanejo", "sertanejo universitário", "sertanejo romântico")),
            Map.entry("World", List.of("afrobeat", "jùjú", "morna", "coladeira", "worldbeat", "indian classical", "hindustani classical")),
            Map.entry("Ópera", List.of("opera")));

    @ConfigProperty(name = "tasty.admin.email")
    String adminEmail;
    @ConfigProperty(name = "tasty.admin.senha")
    String adminSenha;

    @PostConstruct
    void popular() {
        QuarkusTransaction.requiringNew().run(() -> {
            if (GeneroMusical.count() == 0) {
                GENEROS.forEach((nome, mb) -> {
                    GeneroMusical g = new GeneroMusical();
                    g.nome = nome;
                    g.nomesMusicBrainz.addAll(mb);
                    g.persist();
                });
            }
            if (Usuario.count() == 0) {
                Usuario.criar("Admin", adminEmail, adminSenha, Usuario.Role.ADMIN);
            }
        });
    }
}
