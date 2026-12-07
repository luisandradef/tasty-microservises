package tasty.recomendacao;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.*;

import java.util.List;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Tag(name = "Títulos", description = "Filmes e séries do TMDB, guardados num cache local.")
@Path("/titulos")
@RolesAllowed({"USER", "ADMIN"})
public class TituloResource {
    static final String POSTER = "https://image.tmdb.org/t/p/w500";

    @Inject
    Tmdb tmdb;

    @Operation(summary = "Busca filmes e séries no TMDB pelo nome", description = "Grava os resultados no cache local. Com o TMDB fora do ar, busca só no cache.")
    @GET
    public List<Titulo> buscar(@QueryParam("busca") @NotBlank String busca) {
        return tmdb.buscar(busca);
    }

    @Operation(summary = "Detalhe de um título pelo id do TMDB", description = "Lê do cache local e só vai ao TMDB se o título ainda não estiver salvo.")
    @GET
    @Path("/{tmdbId}")
    public Titulo detalhe(@PathParam("tmdbId") int tmdbId, @QueryParam("tipo") @NotNull Titulo.Tipo tipo) {
        Titulo t = Titulo.buscar(tipo, tmdbId);
        return t != null ? t : tmdb.detalhe(tipo, tmdbId);
    }

    static Titulo gravar(Titulo.Tipo tipo, TmdbClient.Item i) {
        Titulo t = Titulo.buscar(tipo, i.id());
        if (t == null) {
            t = new Titulo();
            t.tipo = tipo;
            t.tmdbId = i.id();
        }
        t.nome = tipo == Titulo.Tipo.FILME ? i.title() : i.name();
        t.sinopse = i.overview();
        t.posterUrl = i.posterPath() == null ? null : POSTER + i.posterPath();
        t.notaMedia = i.voteAverage();
        List<Integer> ids = i.genreIds() != null ? i.genreIds()
                : i.genres() == null ? List.of() : i.genres().stream().map(TmdbClient.Genero::id).toList();
        t.generos.clear();
        t.generos.putAll(GenerosTmdb.generos(tipo, ids));
        t.persist();
        return t;
    }
}
