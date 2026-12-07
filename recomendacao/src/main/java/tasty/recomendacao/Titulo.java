package tasty.recomendacao;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.*;

import java.util.HashMap;
import java.util.Map;

/** Cache local do TMDB. Filme e série têm numerações de id independentes no TMDB: a chave é (tmdbId, tipo). */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"tmdbId", "tipo"}))
public class Titulo extends PanacheEntity {
    public enum Tipo { FILME, SERIE }

    @Column(nullable = false)
    public Integer tmdbId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public Tipo tipo;
    public String nome;
    @Column(length = 4000)
    public String sinopse;
    /** Gênero de filme do TMDB (o mesmo de Harmonizacao.generoTmdb) → peso no título (ver GenerosTmdb.generos). */
    @ElementCollection(fetch = FetchType.EAGER)
    @MapKeyColumn(name = "genero")
    @Column(name = "peso")
    public Map<String, Double> generos = new HashMap<>();
    public String posterUrl;
    public Double notaMedia;

    public static Titulo buscar(Tipo tipo, int tmdbId) {
        return find("tipo = ?1 and tmdbId = ?2", tipo, tmdbId).firstResult();
    }
}
