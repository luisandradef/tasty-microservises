package tasty.recomendacao;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;

import java.time.Instant;

@Entity
public class Avaliacao extends PanacheEntity {
    @Column(nullable = false)
    public Long usuarioId;
    public boolean curtiu;
    @Column(length = 1000)
    public String comentario;
    public Instant criadaEm = Instant.now();
    @ManyToOne(optional = false)
    public Titulo titulo;
}
