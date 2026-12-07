package tasty.perfil;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
public class PerfilMusical extends PanacheEntityBase {
    public enum Fonte { MANUAL, SPOTIFY }

    // mesmo id do usuário: o recomendacao consulta /perfis/{usuarioId}
    @Id
    public Long id;
    @JsonIgnore
    @MapsId
    @OneToOne
    public Usuario usuario;
    @Enumerated(EnumType.STRING)
    public Fonte fonte = Fonte.MANUAL;
    public Instant atualizadoEm = Instant.now();
    @ManyToMany(fetch = FetchType.EAGER)
    public Set<GeneroMusical> generos = new HashSet<>();
    @OneToMany(mappedBy = "perfil", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    public Set<ArtistaFavorito> artistas = new HashSet<>();
}
