package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.grpc.CreateMovieProposalRequest;
import dk.via.cinema.grpc.CreateMovieProposalResponse;
import dk.via.cinema.grpc.CreateScreeningFromWinnerRequest;
import dk.via.cinema.grpc.CreateScreeningFromWinnerResponse;
import dk.via.cinema.grpc.MovieProposal;
import dk.via.cinema.grpc.PublishedVotingSession;
import dk.via.cinema.repository.MovieProposalRepository;
import dk.via.cinema.repository.MovieVoteRepository;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import dk.via.cinema.repository.ScreeningRepository;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;

@ExtendWith(MockitoExtension.class)
class MovieProposalGrpcServiceTest {

    @Mock
    private MovieProposalRepository movieProposalRepository;

    @Mock
    private MovieVotingSessionRepository movieVotingSessionRepository;

    @Mock
    private ScreeningRepository screeningRepository;

    @Mock
    private MovieVoteRepository movieVoteRepository;

    @Mock
    private MovieService movieService;

    @Mock
    private ScreeningSlotLock screeningSlotLock;

    private MovieProposalGrpcService movieProposalGrpcService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
            LocalDateTime.of(2026, 1, 1, 10, 0)
                .toInstant(ZoneOffset.UTC),
            ZoneOffset.UTC);

        movieProposalGrpcService = new MovieProposalGrpcService(
            new MovieProposalService(
                movieProposalRepository,
                movieVotingSessionRepository,
                screeningRepository,
                movieVoteRepository,
                movieService,
                screeningSlotLock,
                clock));
    }

    @Test
    void createMovieProposalsReturnsTheStoredSessionAndAllThreeProposals() {
        mockSuccessfulPublication();

        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", threeProposals()), observer);

        assertNull(observer.error, "a successful publication must not report an error");
        assertTrue(observer.completed, "the response must be completed");
        assertEquals(1, observer.values.size());

        CreateMovieProposalResponse response = observer.values.get(0);

        assertTrue(response.getSuccess());
        assertEquals("Movie proposals published successfully.", response.getMessage());
        assertEquals(3L, response.getVotingSessionId());
        assertEquals("OPEN", response.getStatus());

        PublishedVotingSession session = response.getVotingSession();

        assertEquals(3L, session.getVotingSessionId());
        assertEquals(0L, session.getScreeningId());
        assertEquals("2026-12-05T21:00", session.getStartTime());
        assertEquals("Auditorium 2", session.getRoom());
        assertEquals("OPEN", session.getStatus());

        assertEquals(3, session.getProposalsCount());

        assertEquals(100L, session.getProposals(0).getProposalId());
        assertEquals(1, session.getProposals(0).getPosition());
        assertEquals(1L, session.getProposals(0).getMovieId());
        assertEquals("Dune: Part Two", session.getProposals(0).getMovieTitle());
        assertEquals("Paul and the Fremen.",
                session.getProposals(0).getDescription());

        assertEquals(101L, session.getProposals(1).getProposalId());
        assertEquals(2, session.getProposals(1).getPosition());
        assertEquals(2L, session.getProposals(1).getMovieId());
        assertEquals("Oppenheimer", session.getProposals(1).getMovieTitle());

        assertEquals(102L, session.getProposals(2).getProposalId());
        assertEquals(3, session.getProposals(2).getPosition());
        assertEquals(3L, session.getProposals(2).getMovieId());
        assertEquals("Perfect Days", session.getProposals(2).getMovieTitle());
    }

    @Test
    void createMovieProposalsTrimsTheStoredDescription() {
        mockSuccessfulPublication();

        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", List.of(
                        new MovieProposalService.MovieProposalInput(
                                1L, "  Paul and the Fremen.  "),
                        new MovieProposalService.MovieProposalInput(2L, "b"),
                        new MovieProposalService.MovieProposalInput(3L, "c"))),
                observer);

        PublishedVotingSession session = observer.values.get(0).getVotingSession();

        assertEquals("Dune: Part Two", session.getProposals(0).getMovieTitle());
        assertEquals("Paul and the Fremen.",
                session.getProposals(0).getDescription());
    }

    @Test
    void createMovieProposalsWithFourProposalsReportsInvalidArgument() {
        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", List.of(
                        new MovieProposalService.MovieProposalInput(1L, "a"),
                        new MovieProposalService.MovieProposalInput(2L, "b"),
                        new MovieProposalService.MovieProposalInput(3L, "c"),
                        new MovieProposalService.MovieProposalInput(4L, "d"))),
                observer);

        StatusRuntimeException error = observer.status();
        assertEquals(Status.Code.INVALID_ARGUMENT, error.getStatus().getCode());
        assertEquals("No more than three movie proposals are allowed.",
                error.getStatus().getDescription());
        assertTrue(observer.values.isEmpty());
        assertFalse(observer.completed);
    }

    @Test
    void createMovieProposalsWithoutAMovieReportsInvalidArgument() {
        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", List.of(
                        new MovieProposalService.MovieProposalInput(0L, "a"),
                        new MovieProposalService.MovieProposalInput(2L, "b"),
                        new MovieProposalService.MovieProposalInput(3L, "c"))),
                observer);

        assertEquals(Status.Code.INVALID_ARGUMENT,
                observer.status().getStatus().getCode());
    }

    @Test
    void createMovieProposalsWithTheSameMovieTwiceReportsInvalidArgument() {
        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", List.of(
                        new MovieProposalService.MovieProposalInput(1L, "a"),
                        new MovieProposalService.MovieProposalInput(1L, "b"),
                        new MovieProposalService.MovieProposalInput(3L, "c"))),
                observer);

        assertEquals(Status.Code.INVALID_ARGUMENT,
                observer.status().getStatus().getCode());
        assertEquals("The same movie cannot be proposed twice in one voting session.",
                observer.status().getStatus().getDescription());
    }

    @Test
    void createMovieProposalsWithAnOverlongDescriptionReportsInvalidArgument() {
        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", List.of(
                        new MovieProposalService.MovieProposalInput(
                                1L, "A".repeat(256)),
                        new MovieProposalService.MovieProposalInput(2L, "b"),
                        new MovieProposalService.MovieProposalInput(3L, "c"))),
                observer);

        StatusRuntimeException error = observer.status();
        assertEquals(Status.Code.INVALID_ARGUMENT, error.getStatus().getCode());
        assertTrue(error.getStatus().getDescription().contains("255"));
    }

    @Test
    void createMovieProposalsForAnUnknownCatalogueMovieReportsInvalidArgument() {
        when(movieService.requireMovie(1L)).thenReturn(movie(1L, "Dune: Part Two"));
        when(movieService.requireMovie(2L)).thenReturn(movie(2L, "Oppenheimer"));
        when(movieService.requireMovie(99L)).thenThrow(new InvalidRequestException(
                "Movie with id 99 does not exist in the catalogue."));

        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", List.of(
                        new MovieProposalService.MovieProposalInput(1L, "a"),
                        new MovieProposalService.MovieProposalInput(2L, "b"),
                        new MovieProposalService.MovieProposalInput(99L, "c"))),
                observer);

        assertEquals(Status.Code.INVALID_ARGUMENT,
                observer.status().getStatus().getCode());
        assertTrue(observer.status().getStatus().getDescription().contains("99"));
    }

    @Test
    void createMovieProposalsForADuplicatePlannedSlotReportsAlreadyExists() {
        stubMovies();
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse("2026-12-05T21:00:00"), "Auditorium 2"))
                .thenReturn(true);

        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", threeProposals()), observer);

        StatusRuntimeException error = observer.status();
        assertEquals(Status.Code.ALREADY_EXISTS, error.getStatus().getCode());
        assertEquals("A voting session already exists for this planned screening slot.",
                error.getStatus().getDescription());
    }

    @Test
    void createMovieProposalsReportsAlreadyExistsWhenTheUniqueConstraintRejectsTheSession() {
        // Simulates a simultaneous request that published this screening
        // between the existence check and the insert.
        stubMovies();
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse("2026-12-05T21:00:00"), "Auditorium 2"))
                .thenReturn(false);
        when(movieVotingSessionRepository.save(any(MovieVotingSessionEntity.class)))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint "
                                + "\"uq_voting_sessions_planned_slot\""));

        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", threeProposals()), observer);

        StatusRuntimeException error = observer.status();
        assertEquals(Status.Code.ALREADY_EXISTS, error.getStatus().getCode());
        assertEquals("A voting session already exists for this planned screening slot.",
                error.getStatus().getDescription());

        // Database details must never reach the client.
        assertFalse(error.getStatus().getDescription().contains("duplicate key"));
        assertFalse(observer.completed);
    }

    @Test
    void createMovieProposalsReportsUnavailableWhenTheDatabaseIsDown() {
        when(movieService.requireMovie(1L)).thenThrow(
                new DataAccessResourceFailureException(
                        "connection refused by database server"));

        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", threeProposals()), observer);

        StatusRuntimeException error = observer.status();
        assertEquals(Status.Code.UNAVAILABLE, error.getStatus().getCode());
        assertFalse(error.getStatus().getDescription()
                .contains("connection refused"));
        assertFalse(observer.completed);
    }

    @Test
    void createMovieProposalsReportsInternalErrorForAnUnexpectedFailure() {
        when(movieService.requireMovie(1L))
                .thenThrow(new IllegalStateException("unexpected failure"));

        CapturingObserver<CreateMovieProposalResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createMovieProposals(
                request("2026-12-05T21:00:00", "Auditorium 2", threeProposals()), observer);

        StatusRuntimeException error = observer.status();
        assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
        assertEquals("Movie proposals could not be published.",
                error.getStatus().getDescription());
        assertFalse(error.getStatus().getDescription()
                .contains("unexpected failure"));
        assertFalse(observer.completed);
    }

    @Test
    void createScreeningFromWinnerReturnsTheCreatedScreening() {
        MovieVotingSessionEntity session = closedSessionWithWinner(7L);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(screeningRepository.existsByStartTimeAndRoom(
                session.getPlannedStartTime(), "Auditorium 2"))
                .thenReturn(false);
        when(screeningRepository.save(any(ScreeningEntity.class)))
                .thenAnswer(invocation -> {
                    ScreeningEntity saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", 42L);
                    return saved;
                });
        when(movieVotingSessionRepository.save(session))
                .thenReturn(session);

        CapturingObserver<CreateScreeningFromWinnerResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createScreeningFromWinner(
                CreateScreeningFromWinnerRequest.newBuilder()
                        .setVotingSessionId(7L)
                        .build(),
                observer);

        assertNull(observer.error);
        assertTrue(observer.completed);
        assertEquals(1, observer.values.size());

        CreateScreeningFromWinnerResponse response = observer.values.get(0);
        assertTrue(response.getSuccess());
        assertEquals(42L, response.getScreening().getId());
        assertEquals(1L, response.getScreening().getMovieId());
        assertEquals("Dune: Part Two",
                response.getScreening().getMovieTitle());
        assertEquals("Auditorium 2", response.getScreening().getRoom());
    }

    @Test
    void createScreeningFromWinnerForAnOpenSessionReportsFailedPrecondition() {
        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
                LocalDateTime.parse("2026-12-05T21:00:00"),
                "Auditorium 2");
        ReflectionTestUtils.setField(session, "id", 7L);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));

        CapturingObserver<CreateScreeningFromWinnerResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createScreeningFromWinner(
                CreateScreeningFromWinnerRequest.newBuilder()
                        .setVotingSessionId(7L)
                        .build(),
                observer);

        assertEquals(Status.Code.FAILED_PRECONDITION,
                observer.status().getStatus().getCode());
        assertTrue(observer.status().getStatus().getDescription()
                .contains("Voting must be closed"));
    }

    @Test
    void createScreeningFromWinnerForAnUnknownSessionReportsNotFound() {
        when(movieVotingSessionRepository.findByIdForUpdate(99L))
                .thenReturn(Optional.empty());

        CapturingObserver<CreateScreeningFromWinnerResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createScreeningFromWinner(
                CreateScreeningFromWinnerRequest.newBuilder()
                        .setVotingSessionId(99L)
                        .build(),
                observer);

        assertEquals(Status.Code.NOT_FOUND,
                observer.status().getStatus().getCode());
    }

    @Test
    void createScreeningFromWinnerReportsAlreadyExistsWhenTheDatabaseRejectsIt() {
        MovieVotingSessionEntity session = closedSessionWithWinner(7L);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(screeningRepository.existsByStartTimeAndRoom(
                session.getPlannedStartTime(), "Auditorium 2"))
                .thenReturn(false);
        when(screeningRepository.save(any(ScreeningEntity.class)))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint"));

        CapturingObserver<CreateScreeningFromWinnerResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createScreeningFromWinner(
                CreateScreeningFromWinnerRequest.newBuilder()
                        .setVotingSessionId(7L)
                        .build(),
                observer);

        assertEquals(Status.Code.ALREADY_EXISTS,
                observer.status().getStatus().getCode());
    }

    @Test
    void createScreeningFromWinnerReportsUnavailableWhenTheDatabaseIsDown() {
        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenThrow(new DataAccessResourceFailureException(
                        "connection refused"));

        CapturingObserver<CreateScreeningFromWinnerResponse> observer =
                new CapturingObserver<>();

        movieProposalGrpcService.createScreeningFromWinner(
                CreateScreeningFromWinnerRequest.newBuilder()
                        .setVotingSessionId(7L)
                        .build(),
                observer);

        assertEquals(Status.Code.UNAVAILABLE,
                observer.status().getStatus().getCode());
    }

    private static MovieVotingSessionEntity closedSessionWithWinner(long id) {
        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
                LocalDateTime.parse("2026-12-05T21:00:00"),
                "Auditorium 2");
        ReflectionTestUtils.setField(session, "id", id);

        MovieProposalEntity winner = new MovieProposalEntity(
                session, movie(1L, "Dune: Part Two"),
                "Paul and the Fremen.", 1);
        ReflectionTestUtils.setField(winner, "id", 100L);

        session.determineWinner(winner);
        session.close();

        return session;
    }

    private void stubMovies() {
        lenient().when(movieService.requireMovie(1L))
                .thenReturn(movie(1L, "Dune: Part Two"));
        lenient().when(movieService.requireMovie(2L))
                .thenReturn(movie(2L, "Oppenheimer"));
        lenient().when(movieService.requireMovie(3L))
                .thenReturn(movie(3L, "Perfect Days"));
    }

    private void mockSuccessfulPublication() {
        stubMovies();
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse("2026-12-05T21:00:00"), "Auditorium 2"))
                .thenReturn(false);

        when(movieVotingSessionRepository.save(any(MovieVotingSessionEntity.class)))
                .thenAnswer(invocation -> {
                    MovieVotingSessionEntity session = invocation.getArgument(0);
                    ReflectionTestUtils.setField(session, "id", 3L);
                    return session;
                });

        when(movieProposalRepository.saveAll(anyList()))
                .thenAnswer(invocation -> {
                    List<MovieProposalEntity> saved = invocation.getArgument(0);
                    long nextId = 100L;

                    for (MovieProposalEntity proposal : saved) {
                        ReflectionTestUtils.setField(proposal, "id", nextId);
                        nextId++;
                    }

                    return saved;
                });
    }

    private static CreateMovieProposalRequest request(
            String startTime,
            String room,
            List<MovieProposalService.MovieProposalInput> proposals) {

        CreateMovieProposalRequest.Builder builder =
                CreateMovieProposalRequest.newBuilder()
                        .setStartTime(startTime)
                        .setRoom(room);

        for (MovieProposalService.MovieProposalInput proposal : proposals) {
            builder.addProposals(MovieProposal.newBuilder()
                    .setMovieId(proposal.movieId() == null ? 0L : proposal.movieId())
                    .setDescription(proposal.description() == null
                            ? ""
                            : proposal.description())
                    .build());
        }

        return builder.build();
    }

    private static List<MovieProposalService.MovieProposalInput> threeProposals() {
        return List.of(
                new MovieProposalService.MovieProposalInput(
                        1L, "Paul and the Fremen."),
                new MovieProposalService.MovieProposalInput(
                        2L, "The making of the bomb."),
                new MovieProposalService.MovieProposalInput(
                        3L, "A Tokyo toilet cleaner."));
    }

    private static MovieEntity movie(long id, String title) {
        MovieEntity movie = new MovieEntity(title);
        ReflectionTestUtils.setField(movie, "id", id);
        return movie;
    }

    private static ScreeningEntity screening(long id) {
        ScreeningEntity screening = new ScreeningEntity(
                "Dune: Part Two",
                LocalDateTime.of(2026, 12, 5, 21, 0),
                "Auditorium 2");

        ReflectionTestUtils.setField(screening, "id", id);
        return screening;
    }

    /** Minimal observer that records what the service publishes. */
    private static final class CapturingObserver<T>
            implements StreamObserver<T> {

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

        private StatusRuntimeException status() {
            assertNotNull(error, "expected the call to fail");
            assertTrue(error instanceof StatusRuntimeException,
                    "expected a StatusRuntimeException");
            return (StatusRuntimeException) error;
        }
    }
}
