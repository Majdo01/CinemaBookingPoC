package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovieServiceTest {

    @Mock
    private MovieRepository movieRepository;

    private MovieService movieService;

    @BeforeEach
    void setUp() {
        movieService = new MovieService(movieRepository);
    }

    @Test
    void listMoviesReturnsTheDatabaseCatalogue() {
        List<MovieEntity> catalogue = List.of(
                movie(1L, "Dune: Part Two"),
                movie(2L, "Oppenheimer"));

        when(movieRepository.findAllByOrderByTitleAsc()).thenReturn(catalogue);

        assertEquals(catalogue, movieService.listMovies());
    }

    @Test
    void requireMovieReturnsTheCatalogueRecord() {
        MovieEntity dune = movie(1L, "Dune: Part Two");

        when(movieRepository.findById(1L)).thenReturn(Optional.of(dune));

        assertSame(dune, movieService.requireMovie(1L));
    }

    @Test
    void requireMovieRejectsAMissingId() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieService.requireMovie(null));

        assertEquals("A movie from the catalogue must be selected.",
                exception.getMessage());
    }

    @Test
    void requireMovieRejectsAnUnknownId() {
        when(movieRepository.findById(99L)).thenReturn(Optional.empty());

        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieService.requireMovie(99L));

        assertEquals("Movie with id 99 does not exist in the catalogue.",
                exception.getMessage());
    }

    private static MovieEntity movie(long id, String title) {
        MovieEntity movie = new MovieEntity(title);
        ReflectionTestUtils.setField(movie, "id", id);
        return movie;
    }
}
