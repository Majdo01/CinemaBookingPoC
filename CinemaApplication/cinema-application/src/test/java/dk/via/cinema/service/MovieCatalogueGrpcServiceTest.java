package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.grpc.EmptyRequest;
import dk.via.cinema.grpc.MovieList;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MovieCatalogueGrpcServiceTest {

    @Mock
    private MovieService movieService;

    private MovieCatalogueGrpcService movieCatalogueGrpcService;

    @BeforeEach
    void setUp() {
        movieCatalogueGrpcService = new MovieCatalogueGrpcService(movieService);
    }

    @Test
    void listMoviesReturnsTheCatalogueWithIdsAndTitles() {
        when(movieService.listMovies()).thenReturn(List.of(
                movie(1L, "Dune: Part Two"),
                movie(2L, "Oppenheimer"),
                movie(3L, "Perfect Days")));

        CapturingObserver<MovieList> observer = new CapturingObserver<>();

        movieCatalogueGrpcService.listMovies(EmptyRequest.getDefaultInstance(), observer);

        assertTrue(observer.completed);
        assertEquals(1, observer.values.size());

        MovieList list = observer.values.get(0);
        assertEquals(3, list.getMoviesCount());
        assertEquals(1L, list.getMovies(0).getId());
        assertEquals("Dune: Part Two", list.getMovies(0).getTitle());
        assertEquals(3L, list.getMovies(2).getId());
        assertEquals("Perfect Days", list.getMovies(2).getTitle());
    }

    @Test
    void listMoviesReportsInternalErrorWhenTheDatabaseIsDown() {
        when(movieService.listMovies()).thenThrow(
                new DataAccessResourceFailureException("connection refused"));

        CapturingObserver<MovieList> observer = new CapturingObserver<>();

        movieCatalogueGrpcService.listMovies(EmptyRequest.getDefaultInstance(), observer);

        assertNotNull(observer.error);
        StatusRuntimeException error = (StatusRuntimeException) observer.error;
        assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
        assertEquals("The movie catalogue could not be loaded.",
                error.getStatus().getDescription());
        assertFalse(error.getStatus().getDescription().contains("connection refused"));
        assertFalse(observer.completed);
    }

    private static MovieEntity movie(long id, String title) {
        MovieEntity movie = new MovieEntity(title);
        ReflectionTestUtils.setField(movie, "id", id);
        return movie;
    }

    private static final class CapturingObserver<T> implements StreamObserver<T> {

        private final List<T> values = new ArrayList<>();
        private Throwable error;
        private boolean completed;

        @Override
        public void onNext(T value) {
            values.add(value);
        }

        @Override
        public void onError(Throwable throwable) {
            this.error = throwable;
        }

        @Override
        public void onCompleted() {
            this.completed = true;
        }
    }
}
