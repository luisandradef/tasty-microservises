package tasty.perfil;

import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

@Tag(name = "Perfil musical", description = "Gêneros e artistas favoritos. USER mexe só no próprio perfil; ADMIN em qualquer um.")
@Path("/perfis/{id}")
@RolesAllowed({"USER", "ADMIN"})
public class PerfilResource {
    public record NovosGeneros(@NotEmpty List<@NotNull Long> generoIds) {}
    /** No máximo 10 por chamada: cada artista leva cerca de 2 s no MusicBrainz. */
    public record NovosArtistas(@NotEmpty @Size(max = 10) List<@NotBlank String> nomes) {}

    @Inject
    JsonWebToken jwt;
    @Inject
    MusicBrainz musicBrainz;

    private PerfilMusical perfil(Long id) {
        Acesso.exigirDonoOuAdmin(jwt, id);
        return PerfilMusical.<PerfilMusical>findByIdOptional(id).orElseThrow(NotFoundException::new);
    }

    @Operation(summary = "Mostra o perfil com gêneros e artistas")
    @GET
    public PerfilMusical buscar(@PathParam("id") Long id) {
        return perfil(id);
    }

    @Operation(summary = "Adiciona gêneros favoritos (lista de ids)")
    @POST
    @Path("/generos")
    @Transactional
    public PerfilMusical adicionarGeneros(@PathParam("id") Long id, @Valid @NotNull NovosGeneros n) {
        PerfilMusical p = perfil(id);
        for (Long generoId : n.generoIds()) {
            GeneroMusical g = GeneroMusical.<GeneroMusical>findByIdOptional(generoId)
                    .orElseThrow(() -> new NotFoundException("Gênero não encontrado: " + generoId));
            if (p.generos.add(g)) {
                p.atualizadoEm = Instant.now();
            }
        }
        return p;
    }

    @Operation(summary = "Remove um gênero favorito")
    @DELETE
    @Path("/generos/{generoId}")
    @Transactional
    public void removerGenero(@PathParam("id") Long id, @PathParam("generoId") Long generoId) {
        PerfilMusical p = perfil(id);
        if (p.generos.removeIf(g -> g.id.equals(generoId))) {
            p.atualizadoEm = Instant.now();
        }
    }

    @Operation(summary = "Adiciona artistas favoritos (até 10) e busca os gêneros de cada um no MusicBrainz")
    @POST
    @Path("/artistas")
    public Response adicionarArtistas(@PathParam("id") Long id, @Valid @NotNull NovosArtistas n) {
        List<String> nomes = n.nomes().stream().map(String::strip).toList();
        // acesso, 404 e duplicidade antes de gastar chamadas ao MusicBrainz
        Set<String> vistos = new HashSet<>();
        perfil(id).artistas.forEach(a -> vistos.add(a.nome.toLowerCase(Locale.ROOT)));
        for (String nome : nomes) {
            if (!vistos.add(nome.toLowerCase(Locale.ROOT))) {
                throw new ClientErrorException("Artista repetido ou já no perfil: " + nome, Response.Status.CONFLICT);
            }
        }
        // fora da transação: a consulta ao MusicBrainz leva segundos
        List<MusicBrainz.Resultado> resultados = nomes.stream().map(musicBrainz::buscarGeneros).toList();
        List<ArtistaFavorito> artistas = QuarkusTransaction.requiringNew().call(() -> {
            PerfilMusical p = PerfilMusical.findById(id);
            List<ArtistaFavorito> novos = new ArrayList<>();
            for (int i = 0; i < nomes.size(); i++) {
                ArtistaFavorito a = new ArtistaFavorito();
                a.nome = nomes.get(i);
                a.perfil = p;
                a.aplicar(resultados.get(i));
                a.persist();
                p.artistas.add(a);
                novos.add(a);
            }
            p.atualizadoEm = Instant.now();
            return novos;
        });
        return Response.status(Response.Status.CREATED).entity(artistas).build();
    }

    @Operation(summary = "Remove um artista favorito")
    @DELETE
    @Path("/artistas/{artistaId}")
    @Transactional
    public void removerArtista(@PathParam("id") Long id, @PathParam("artistaId") Long artistaId) {
        PerfilMusical p = perfil(id);
        if (p.artistas.removeIf(a -> a.id.equals(artistaId))) {
            p.atualizadoEm = Instant.now();
        }
    }
}
