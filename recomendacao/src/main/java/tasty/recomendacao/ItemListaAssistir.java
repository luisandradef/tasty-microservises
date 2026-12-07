package tasty.recomendacao;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;

import java.time.Instant;

@Entity
public class ItemListaAssistir extends PanacheEntity {
    @Column(nullable = false)
    public Long usuarioId;
    public Instant adicionadoEm = Instant.now();
    @ManyToOne(optional = false)
    public Titulo titulo;
}
