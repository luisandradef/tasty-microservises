package tasty.recomendacao;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;

/** Regra: gênero musical → gênero do TMDB (nome do gênero de filme, ver GenerosTmdb) com peso de afinidade. */
@Entity
public class Harmonizacao extends PanacheEntity {
    @Column(nullable = false)
    public String generoMusical;
    @Column(nullable = false)
    public String generoTmdb;
    public double peso;
}
