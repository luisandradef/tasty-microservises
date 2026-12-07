package tasty.perfil;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static tasty.perfil.ArtistaTest.votos;

class CorteMusicBrainzTest {
    @Test
    void mantemSoQuemTemPeloMenos25PorCentoDoMaisVotado() {
        assertEquals(List.of("pop", "country"),
                MusicBrainz.principais(votos("pop", 40, "country", 10, "jazz", 9), false));
    }

    @Test
    void artistaComUmVotoPorGeneroMantemTodos() {
        assertEquals(List.of("axé", "latin pop", "samba-reggae"),
                MusicBrainz.principais(votos("axé", 1, "latin pop", 1, "samba-reggae", 1), false));
    }

    @Test
    void ignoraVotosZeradosNulosESemNome() {
        assertEquals(List.of("rock"), MusicBrainz.principais(votos("rock", 3, "pop", 0, "jazz", null, null, 5), false));
        assertEquals(List.of(), MusicBrainz.principais(null, false));
        assertEquals(List.of(), MusicBrainz.principais(List.of(), false));
    }

    @Test
    void normalizaParaMinusculas() {
        assertEquals(List.of("hip hop"), MusicBrainz.principais(votos("Hip Hop", 2, "hip hop", 1), false));
    }

    @Test
    void funkVariaPeloPais() {
        assertEquals(List.of("funk carioca"), MusicBrainz.principais(votos("funk", 4), true));
        assertEquals(List.of("funk"), MusicBrainz.principais(votos("funk", 4), false));
    }

    @Test
    void brasileiroPeloCountryOuPelaArea() {
        assertTrue(MusicBrainz.brasileiro(new MusicBrainzClient.Artista("1", "a", null, "BR", null, null, null)));
        assertTrue(MusicBrainz.brasileiro(new MusicBrainzClient.Artista("1", "a", null, null,
                new MusicBrainzClient.Area(List.of("BR")), null, null)));
        assertFalse(MusicBrainz.brasileiro(new MusicBrainzClient.Artista("1", "a", null, "US",
                new MusicBrainzClient.Area(null), null, null)));
        assertFalse(MusicBrainz.brasileiro(new MusicBrainzClient.Artista("1", "a", null, null, null, null, null)));
    }
}
