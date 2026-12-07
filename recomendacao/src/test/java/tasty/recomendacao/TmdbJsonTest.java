package tasty.recomendacao;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** O mock do Rest Client não passa pelo Jackson: confere aqui o mapeamento do JSON do TMDB (snake_case). */
class TmdbJsonTest {
    final ObjectMapper json = JsonMapper.builder().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    @Test
    void busca() throws Exception {
        TmdbClient.Pagina p = json.readValue("""
                {"page":1,"results":[
                  {"id":157336,"media_type":"movie","title":"Interestelar","overview":"Sinopse","poster_path":"/a.jpg",
                   "vote_average":8.4,"genre_ids":[12,18,878],"adult":false},
                  {"id":1396,"media_type":"tv","name":"Breaking Bad","genre_ids":[18,80],"vote_average":8.9}]}
                """, TmdbClient.Pagina.class);
        TmdbClient.Item filme = p.results().get(0);
        assertEquals("movie", filme.mediaType());
        assertEquals("/a.jpg", filme.posterPath());
        assertEquals(8.4, filme.voteAverage());
        assertEquals(List.of(12, 18, 878), filme.genreIds());
        assertEquals("Breaking Bad", p.results().get(1).name());
    }

    @Test
    void detalheTrazGenresEmVezDeGenreIds() throws Exception {
        TmdbClient.Item i = json.readValue("""
                {"id":1396,"name":"Breaking Bad","genres":[{"id":18,"name":"Drama"},{"id":80,"name":"Crime"}]}
                """, TmdbClient.Item.class);
        assertNull(i.genreIds());
        assertEquals(List.of(18, 80), i.genres().stream().map(TmdbClient.Genero::id).toList());
    }
}
