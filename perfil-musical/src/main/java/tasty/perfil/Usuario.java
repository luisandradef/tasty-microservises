package tasty.perfil;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
public class Usuario extends PanacheEntity {
    public enum Role { USER, ADMIN }

    public String nome;
    @Column(unique = true, nullable = false)
    public String email;
    @JsonIgnore
    public String senhaHash;
    @Enumerated(EnumType.STRING)
    public Role role;
    public Instant criadoEm = Instant.now();
    @JsonIgnore
    @OneToOne(mappedBy = "usuario", cascade = CascadeType.ALL, orphanRemoval = true)
    public PerfilMusical perfil;

    public static Usuario criar(String nome, String email, String senha, Role role) {
        Usuario u = new Usuario();
        u.nome = nome;
        u.email = email;
        u.senhaHash = BcryptUtil.bcryptHash(senha);
        u.role = role;
        u.perfil = new PerfilMusical();
        u.perfil.usuario = u;
        u.persist();
        return u;
    }
}
