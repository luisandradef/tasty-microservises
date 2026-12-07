package tasty.perfil;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

import java.util.HashSet;
import java.util.Set;

@Entity
public class ArtistaFavorito extends PanacheEntity {
    public String nome;
    /** como o MusicBrainz encontrou (permite conferir se a busca acertou o artista) */
    public String nomeEncontrado;
    public String mbid;
    public String spotifyId;
    /** MusicBrainz falhou no cadastro: o Reenriquecimento tenta de novo depois. */
    @ColumnDefault("false") // bancos que já têm artistas recebem a coluna sem erro (schema update)
    public boolean enriquecimentoPendente;
    @JsonIgnore
    @ManyToOne(optional = false)
    public PerfilMusical perfil;
    @ManyToMany(fetch = FetchType.EAGER)
    public Set<GeneroMusical> generos = new HashSet<>();

    void aplicar(MusicBrainz.Resultado r) {
        mbid = r.mbid();
        nomeEncontrado = r.nomeEncontrado();
        enriquecimentoPendente = r.falhou();
        generos.clear();
        generos.addAll(GeneroMusical.correspondentes(r.generos()));
    }
}
