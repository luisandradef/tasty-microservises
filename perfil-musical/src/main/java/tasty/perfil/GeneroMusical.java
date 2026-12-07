package tasty.perfil;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
public class GeneroMusical extends PanacheEntity {
    @Column(unique = true, nullable = false)
    public String nome;
    /** Nomes de gênero do MusicBrainz (minúsculos) que equivalem a este gênero. */
    @ElementCollection(fetch = FetchType.EAGER)
    public Set<String> nomesMusicBrainz = new HashSet<>();

    /** Gêneros da aplicação correspondentes aos nomes do MusicBrainz; nomes sem correspondência são ignorados. */
    public static List<GeneroMusical> correspondentes(Collection<String> nomesMb) {
        if (nomesMb.isEmpty()) {
            return List.of();
        }
        return list("select distinct g from GeneroMusical g join g.nomesMusicBrainz n where n in ?1",
                nomesMb.stream().map(String::toLowerCase).toList());
    }
}
