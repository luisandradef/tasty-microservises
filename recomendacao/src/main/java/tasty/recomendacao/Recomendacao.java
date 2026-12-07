package tasty.recomendacao;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
public class Recomendacao extends PanacheEntity {
    public enum Nivel {
        COMBINA_TOTALMENTE("Combina totalmente com você"),
        PROVAVEL("Provável que você goste"),
        EXPLORAR("Veja mais do que você pode gostar");

        public final String mensagem;

        Nivel(String mensagem) {
            this.mensagem = mensagem;
        }

        /** Faixas da seção 4.5. */
        static Nivel de(int score) {
            return score >= 85 ? COMBINA_TOTALMENTE : score >= 60 ? PROVAVEL : EXPLORAR;
        }
    }

    /** Referência lógica ao usuário do perfil-musical (sem chave estrangeira entre bancos). */
    @Column(nullable = false)
    public Long usuarioId;
    public int score;
    @Enumerated(EnumType.STRING)
    public Nivel nivel;
    @Column(length = 1000)
    public String justificativa;
    public Instant geradaEm = Instant.now();
    @ManyToOne(optional = false)
    public Titulo titulo;

    public String getMensagem() {
        return nivel == null ? null : nivel.mensagem;
    }
}
