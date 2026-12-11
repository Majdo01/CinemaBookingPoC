package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.repository.MovieProposalRepository;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import dk.via.cinema.repository.ScreeningRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;

@ExtendWith(MockitoExtension.class)
class MovieProposalServiceTest {

    @Mock
    private MovieProposalRepository movieProposalRepository;

    @Mock
    private MovieVotingSessionRepository movieVotingSessionRepository;

    @Mock
    private ScreeningRepository screeningRepository;

    @Mock
    private MovieService movieService;

    private MovieProposalService movieProposalService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
            LocalDateTime.of(2026, 1, 1, 10, 0)
                .toInstant(ZoneOffset.UTC),
            ZoneOffset.UTC);

        movieProposalService = new MovieProposalService(
            movieProposalRepository,
            movieVotingSessionRepository,
            screeningRepository,
            movieService,
            clock);
    }

    @Test
    void createAndPublishProposalsStoresTheSessionAndTheThreeOrderedProposals() {
        stubMovies();
        stubSuccessfulSave();

        MovieProposalService.PublishedProposals published =
                movieProposalService.createAndPublishProposals(
                        10L, threeProposals());

        assertEquals(3L, published.votingSession().getId());
        assertEquals("OPEN", published.votingSession().getStatus());
        assertEquals(10L, published.votingSession().getScreening().getId());

        assertEquals(3, published.proposals().size());

        // The titles come from the catalogue, not from the request.
        assertEquals(1L, published.proposals().get(0).getMovieId());
        assertEquals("Dune: Part Two", published.proposals().get(0).getMovieTitle());
        assertEquals("Paul and the Fremen.",
                published.proposals().get(0).getDescription());
        assertEquals(1, published.proposals().get(0).getPosition());

        assertEquals(2L, published.proposals().get(1).getMovieId());
        assertEquals("Oppenheimer", published.proposals().get(1).getMovieTitle());
        assertEquals(2, published.proposals().get(1).getPosition());

        assertEquals(3L, published.proposals().get(2).getMovieId());
        assertEquals("Perfect Days", published.proposals().get(2).getMovieTitle());
        assertEquals(3, published.proposals().get(2).getPosition());

        assertEquals(100L, published.proposals().get(0).getId());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<MovieProposalEntity>> captor =
                ArgumentCaptor.forClass(Iterable.class);

        verify(movieProposalRepository).saveAll(captor.capture());

        List<MovieProposalEntity> stored = new ArrayList<>();
        captor.getValue().forEach(stored::add);
        assertEquals(3, stored.size());
        assertEquals(3L, stored.get(0).getVotingSession().getId());
        assertEquals("Dune: Part Two", stored.get(0).getMovieTitle());
        assertEquals(1L, stored.get(0).getMovieId());
    }

    @Test
    void createAndPublishProposalsAllowsASecondScreeningWhileAnotherSessionIsOpen() {
        when(movieService.requireMovie(1L)).thenReturn(movie(1L, "Dune: Part Two"));
        when(movieService.requireMovie(2L)).thenReturn(movie(2L, "Oppenheimer"));
        when(movieService.requireMovie(3L)).thenReturn(movie(3L, "Perfect Days"));
        when(screeningRepository.findById(10L))
                .thenReturn(Optional.of(screening(10L)));
        when(screeningRepository.findById(11L))
                .thenReturn(Optional.of(screening(11L)));
        when(movieVotingSessionRepository.existsByScreening_Id(10L))
                .thenReturn(false);
        when(movieVotingSessionRepository.existsByScreening_Id(11L))
                .thenReturn(false);
        when(movieVotingSessionRepository.save(any(MovieVotingSessionEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(movieProposalRepository.saveAll(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        movieProposalService.createAndPublishProposals(10L, threeProposals());
        movieProposalService.createAndPublishProposals(11L, threeProposals());

        // Two different screening slots both keep an OPEN session: there is no
        // global "only one open session" rule any more.
        verify(movieVotingSessionRepository, org.mockito.Mockito.times(2))
                .save(any(MovieVotingSessionEntity.class));
    }

    @Test
    void createAndPublishProposalsRejectsFewerThanThreeProposals() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(new MovieProposalService.MovieProposalInput(
                                1L, "Paul and the Fremen."))));

        assertEquals("Exactly three movie proposals are required.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsMoreThanThreeProposals() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(
                                new MovieProposalService.MovieProposalInput(1L, "a"),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c"),
                                new MovieProposalService.MovieProposalInput(4L, "d"))));

        assertEquals("Exactly three movie proposals are required.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsANullProposalList() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(10L, null));

        assertEquals("Exactly three movie proposals are required.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsAProposalWithoutAMovie() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(
                                new MovieProposalService.MovieProposalInput(null, "a"),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c"))));

        assertEquals("A movie from the catalogue must be selected for every proposal.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsTheSameMovieTwice() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(
                                new MovieProposalService.MovieProposalInput(1L, "a"),
                                new MovieProposalService.MovieProposalInput(1L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c"))));

        assertEquals("The same movie cannot be proposed twice in one voting session.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsAnUnknownCatalogueMovie() {
        when(movieService.requireMovie(1L)).thenReturn(movie(1L, "Dune: Part Two"));
        when(movieService.requireMovie(2L)).thenReturn(movie(2L, "Oppenheimer"));
        when(movieService.requireMovie(99L)).thenThrow(new InvalidRequestException(
                "Movie with id 99 does not exist in the catalogue."));

        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(
                                new MovieProposalService.MovieProposalInput(1L, "a"),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(99L, "c"))));

        assertEquals("Movie with id 99 does not exist in the catalogue.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository);
    }

    @Test
    void createAndPublishProposalsRejectsAnEmptyDescription() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(
                                new MovieProposalService.MovieProposalInput(1L, " "),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c"))));

        assertEquals("Movie description is required.", exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsAProposalThatIsNull() {
        List<MovieProposalService.MovieProposalInput> proposals =
                new ArrayList<>(threeProposals());
        proposals.set(1, null);

        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(10L, proposals));

        assertEquals("Movie proposal cannot be empty.", exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsADescriptionLongerThan255Characters() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(
                                new MovieProposalService.MovieProposalInput(
                                        1L, "a".repeat(256)),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c"))));

        assertEquals("A description cannot exceed 255 characters.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsAcceptsExactly255Characters() {
        stubMovies();
        stubSuccessfulSave();

        MovieProposalService.PublishedProposals published =
                movieProposalService.createAndPublishProposals(
                        10L,
                        List.of(
                                new MovieProposalService.MovieProposalInput(
                                        1L, "a".repeat(255)),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c")));

        assertEquals(255, published.proposals().get(0).getDescription().length());
    }

    @Test
    void createAndPublishProposalsReportsAnUnknownScreening() {
        when(movieService.requireMovie(1L)).thenReturn(movie(1L, "Dune: Part Two"));
        when(movieService.requireMovie(2L)).thenReturn(movie(2L, "Oppenheimer"));
        when(movieService.requireMovie(3L)).thenReturn(movie(3L, "Perfect Days"));
        when(screeningRepository.findById(99L)).thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> movieProposalService.createAndPublishProposals(
                        99L, threeProposals()));

        assertEquals("Screening with id 99 does not exist.",
                exception.getMessage());

        verify(movieVotingSessionRepository, never())
                .save(any(MovieVotingSessionEntity.class));
        verifyNoInteractions(movieProposalRepository);
    }

    @Test
    void createAndPublishProposalsRejectsASecondSessionForTheSameScreening() {
        when(movieService.requireMovie(1L)).thenReturn(movie(1L, "Dune: Part Two"));
        when(movieService.requireMovie(2L)).thenReturn(movie(2L, "Oppenheimer"));
        when(movieService.requireMovie(3L)).thenReturn(movie(3L, "Perfect Days"));
        when(screeningRepository.findById(10L))
                .thenReturn(Optional.of(screening(10L)));
        when(movieVotingSessionRepository.existsByScreening_Id(10L))
                .thenReturn(true);

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L, threeProposals()));

        assertEquals("A voting session already exists for this screening.",
                exception.getMessage());

        verify(movieVotingSessionRepository, never())
                .save(any(MovieVotingSessionEntity.class));
        verifyNoInteractions(movieProposalRepository);
    }

    @Test
    void createAndPublishProposalsPropagatesAFailureWhileTheProposalsAreSaved() {
        stubMovies();
        when(screeningRepository.findById(10L))
                .thenReturn(Optional.of(screening(10L)));
        when(movieVotingSessionRepository.existsByScreening_Id(10L))
                .thenReturn(false);
        when(movieVotingSessionRepository.save(any(MovieVotingSessionEntity.class)))
                .thenAnswer(invocation -> {
                    MovieVotingSessionEntity session = invocation.getArgument(0);
                    ReflectionTestUtils.setField(session, "id", 3L);
                    return session;
                });
        when(movieProposalRepository.saveAll(anyList()))
                .thenThrow(new DataIntegrityViolationException(
                        "duplicate key value violates unique constraint "
                                + "\"uq_movie_proposals_session_position\""));

        // The exception leaves @Transactional, so Spring rolls back the session
        // insert together with the proposals: nothing is written.
        assertThrows(
                DataIntegrityViolationException.class,
                () -> movieProposalService.createAndPublishProposals(
                        10L, threeProposals()));
    }

    @Test
    void closeVotingSessionClosesAnOpenSessionAndStoresIt() {
        MovieVotingSessionEntity session = openSession(7L);

        when(movieVotingSessionRepository.findById(7L))
                .thenReturn(Optional.of(session));
        when(movieVotingSessionRepository.save(session))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MovieVotingSessionEntity closed =
                movieProposalService.closeVotingSession(7L);

        assertEquals(7L, closed.getId());
        assertEquals("CLOSED", closed.getStatus());
        assertEquals("CLOSED", session.getStatus());

        // The same entity is returned by the repository, so the endpoint
        // answers with the status that was really stored.
        verify(movieVotingSessionRepository).save(session);
    }

    @Test
    void closeVotingSessionRejectsAnInvalidId() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.closeVotingSession(0L));

        assertEquals("Invalid voting session ID.", exception.getMessage());

        assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.closeVotingSession(-1L));

        assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.closeVotingSession(null));

        verifyNoInteractions(movieVotingSessionRepository);
    }

    @Test
    void closeVotingSessionReportsAnUnknownSession() {
        when(movieVotingSessionRepository.findById(99L))
                .thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> movieProposalService.closeVotingSession(99L));

        assertEquals("Voting session does not exist.", exception.getMessage());

        verify(movieVotingSessionRepository, never())
                .save(any(MovieVotingSessionEntity.class));
    }

    @Test
    void closeVotingSessionRejectsASessionThatIsAlreadyClosed() {
        MovieVotingSessionEntity session = openSession(7L);
        session.close();

        when(movieVotingSessionRepository.findById(7L))
                .thenReturn(Optional.of(session));

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.closeVotingSession(7L));

        assertEquals("Voting session is already closed.",
                exception.getMessage());

        verify(movieVotingSessionRepository, never())
                .save(any(MovieVotingSessionEntity.class));
    }

    @Test
    void removeMovieProposalMarksTheProposalRemovedAndStoresIt() {
        MovieProposalEntity proposal = openProposal(42L);

        when(movieProposalRepository.findById(42L))
                .thenReturn(Optional.of(proposal));
        when(movieProposalRepository.save(proposal))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MovieProposalEntity removed =
                movieProposalService.removeMovieProposal(42L);

        assertEquals(42L, removed.getId());
        assertEquals("REMOVED", removed.getStatus());
        assertEquals("REMOVED", proposal.getStatus());

        verify(movieProposalRepository).save(proposal);
    }

    @Test
    void removeMovieProposalRejectsAnInvalidId() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.removeMovieProposal(0L));

        assertEquals("Invalid movie proposal ID.", exception.getMessage());

        assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.removeMovieProposal(-1L));

        assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.removeMovieProposal(null));

        verifyNoInteractions(movieProposalRepository);
    }

    @Test
    void removeMovieProposalReportsAnUnknownProposal() {
        when(movieProposalRepository.findById(99L))
                .thenReturn(Optional.empty());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> movieProposalService.removeMovieProposal(99L));

        assertEquals("Movie proposal does not exist.",
                exception.getMessage());

        verify(movieProposalRepository, never())
                .save(any(MovieProposalEntity.class));
    }

    @Test
    void removeMovieProposalRejectsAProposalThatIsAlreadyRemoved() {
        MovieProposalEntity proposal = openProposal(42L);
        proposal.remove();

        when(movieProposalRepository.findById(42L))
                .thenReturn(Optional.of(proposal));

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.removeMovieProposal(42L));

        assertEquals("Movie proposal is already removed.",
                exception.getMessage());

        verify(movieProposalRepository, never())
                .save(any(MovieProposalEntity.class));
    }

    private static MovieVotingSessionEntity openSession(long id) {
        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
                screening(10L));

        ReflectionTestUtils.setField(session, "id", id);

        return session;
    }

    private static MovieProposalEntity openProposal(long id) {
        MovieProposalEntity proposal = new MovieProposalEntity(
                openSession(7L),
                movie(1L, "Dune: Part Two"),
                "Paul and the Fremen.",
                1);

        ReflectionTestUtils.setField(proposal, "id", id);

        return proposal;
    }

    private void stubMovies() {
        lenient().when(movieService.requireMovie(1L))
                .thenReturn(movie(1L, "Dune: Part Two"));
        lenient().when(movieService.requireMovie(2L))
                .thenReturn(movie(2L, "Oppenheimer"));
        lenient().when(movieService.requireMovie(3L))
                .thenReturn(movie(3L, "Perfect Days"));
    }

    private void stubSuccessfulSave() {
        when(screeningRepository.findById(10L))
                .thenReturn(Optional.of(screening(10L)));
        when(movieVotingSessionRepository.existsByScreening_Id(10L))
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
        assertNotNull(movie.getId());
        return movie;
    }

    private static ScreeningEntity screening(long id) {
        ScreeningEntity screening = new ScreeningEntity(
                "Dune: Part Two",
                LocalDateTime.of(2026, 12, 5, 21, 0),
                "Auditorium 2");

        ReflectionTestUtils.setField(screening, "id", id);
        assertNotNull(screening.getId());

        return screening;
    }
}
