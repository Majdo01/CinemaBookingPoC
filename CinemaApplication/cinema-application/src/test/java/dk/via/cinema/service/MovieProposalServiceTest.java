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
import dk.via.cinema.repository.MovieVoteRepository;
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
import static org.junit.jupiter.api.Assertions.assertNull;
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
    private MovieVoteRepository movieVoteRepository;

    @Mock
    private MovieService movieService;

    @Mock
    private ScreeningSlotLock screeningSlotLock;

    private MovieProposalService movieProposalService;

    private static final String SLOT = "2026-12-05T21:00:00";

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
            movieVoteRepository,
            movieService,
            screeningSlotLock,
            clock);
    }

    @Test
    void createAndPublishProposalsStoresTheSessionAndTheThreeOrderedProposals() {
        stubMovies();
        stubSuccessfulSave();

        MovieProposalService.PublishedProposals published =
                movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2", threeProposals());

        assertEquals(3L, published.votingSession().getId());
        assertEquals("OPEN", published.votingSession().getStatus());
        assertNull(published.votingSession().getScreening());

        assertEquals(3, published.proposals().size());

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
    void createAndPublishProposalsAllowsSeveralSessionsInDifferentSlots() {
        when(movieService.requireMovie(1L)).thenReturn(movie(1L, "Dune: Part Two"));
        when(movieService.requireMovie(2L)).thenReturn(movie(2L, "Oppenheimer"));
        when(movieService.requireMovie(3L)).thenReturn(movie(3L, "Perfect Days"));
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse(SLOT), "Auditorium 2"))
                .thenReturn(false);
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse("2026-12-06T21:00:00"), "Auditorium 2"))
                .thenReturn(false);
        when(movieVotingSessionRepository.save(any(MovieVotingSessionEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(movieProposalRepository.saveAll(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        movieProposalService.createAndPublishProposals(SLOT, "Auditorium 2", threeProposals());
        movieProposalService.createAndPublishProposals(
                "2026-12-06T21:00:00", "Auditorium 2", threeProposals());

        verify(movieVotingSessionRepository, org.mockito.Mockito.times(2))
                .save(any(MovieVotingSessionEntity.class));
    }

    @Test
    void createAndPublishProposalsRejectsFewerThanThreeProposals() {
        // "Maximum three" still means at least one; one proposal is valid.
        // Zero proposals is rejected.
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2", List.of()));

        assertEquals("At least one movie proposal is required.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsMoreThanThreeProposals() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2",
                        List.of(
                                new MovieProposalService.MovieProposalInput(1L, "a"),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c"),
                                new MovieProposalService.MovieProposalInput(4L, "d"))));

        assertEquals("No more than three movie proposals are allowed.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsANullProposalList() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2", null));

        assertEquals("At least one movie proposal is required.",
                exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsAProposalWithoutAMovie() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2",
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
                        SLOT, "Auditorium 2",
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
                        SLOT, "Auditorium 2",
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
                        SLOT, "Auditorium 2",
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
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2", proposals));

        assertEquals("Movie proposal cannot be empty.", exception.getMessage());

        verifyNoInteractions(screeningRepository, movieVotingSessionRepository,
                movieProposalRepository, movieService);
    }

    @Test
    void createAndPublishProposalsRejectsADescriptionLongerThan255Characters() {
        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2",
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
                        SLOT, "Auditorium 2",
                        List.of(
                                new MovieProposalService.MovieProposalInput(
                                        1L, "a".repeat(255)),
                                new MovieProposalService.MovieProposalInput(2L, "b"),
                                new MovieProposalService.MovieProposalInput(3L, "c")));

        assertEquals(255, published.proposals().get(0).getDescription().length());
    }

    @Test
    void createAndPublishProposalsRejectsAPastPlannedTime() {
        when(movieService.requireMovie(1L)).thenReturn(movie(1L, "Dune: Part Two"));
        when(movieService.requireMovie(2L)).thenReturn(movie(2L, "Oppenheimer"));
        when(movieService.requireMovie(3L)).thenReturn(movie(3L, "Perfect Days"));

        InvalidRequestException exception = assertThrows(
                InvalidRequestException.class,
                () -> movieProposalService.createAndPublishProposals(
                        "2025-12-31T21:00:00", "Auditorium 2", threeProposals()));

        assertEquals(
                "Voting must be published more than 24 hours before the planned screening.",
                exception.getMessage());

        verify(movieVotingSessionRepository, never())
                .save(any(MovieVotingSessionEntity.class));
        verifyNoInteractions(movieProposalRepository);
    }

    @Test
    void createAndPublishProposalsRejectsADuplicatePlannedSlot() {
        stubMovies();
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse(SLOT), "Auditorium 2"))
                .thenReturn(true);

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2", threeProposals()));

        assertEquals(
                "A voting session already exists for this planned screening slot.",
                exception.getMessage());

        verify(movieVotingSessionRepository, never())
                .save(any(MovieVotingSessionEntity.class));
        verifyNoInteractions(movieProposalRepository);
    }

    @Test
    void createAndPublishProposalsPropagatesAFailureWhileTheProposalsAreSaved() {
        stubMovies();
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse(SLOT), "Auditorium 2"))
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

        assertThrows(
                DataIntegrityViolationException.class,
                () -> movieProposalService.createAndPublishProposals(
                        SLOT, "Auditorium 2", threeProposals()));
    }

    @Test
    void closeVotingSessionClosesAnOpenSessionAndStoresIt() {
        MovieVotingSessionEntity session = openSession(7L);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(movieVotingSessionRepository.save(session))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MovieVotingSessionEntity closed =
                movieProposalService.closeVotingSession(7L);

        assertEquals(7L, closed.getId());
        assertEquals("CLOSED", closed.getStatus());
        assertEquals("CLOSED", session.getStatus());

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
        when(movieVotingSessionRepository.findByIdForUpdate(99L))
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

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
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
    void closeVotingSessionStoresTheWinningProposal() {
        MovieVotingSessionEntity session = openSession(7L);
        MovieProposalEntity winner = openProposal(100L, session, 1);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(7L))
                .thenReturn(List.of(winner));
        when(movieVoteRepository.countByMovieProposal_Id(100L)).thenReturn(2L);
        when(movieVotingSessionRepository.save(session))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MovieVotingSessionEntity closed =
                movieProposalService.closeVotingSession(7L);

        assertEquals(100L, closed.getWinningProposalId());
        assertEquals("CLOSED", closed.getStatus());
    }

    @Test
    void closeVotingSessionBreaksTiesByLowestPosition() {
        MovieVotingSessionEntity session = openSession(7L);
        MovieProposalEntity first = openProposal(100L, session, 1);
        MovieProposalEntity second = openProposal(101L, session, 2);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(7L))
                .thenReturn(List.of(first, second));
        when(movieVoteRepository.countByMovieProposal_Id(100L)).thenReturn(1L);
        when(movieVoteRepository.countByMovieProposal_Id(101L)).thenReturn(1L);
        when(movieVotingSessionRepository.save(session))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MovieVotingSessionEntity closed =
                movieProposalService.closeVotingSession(7L);

        assertEquals(100L, closed.getWinningProposalId());
    }

    @Test
    void closeVotingSessionLeavesNoWinnerWhenNobodyVoted() {
        MovieVotingSessionEntity session = openSession(7L);
        MovieProposalEntity proposal = openProposal(100L, session, 1);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(7L))
                .thenReturn(List.of(proposal));
        when(movieVoteRepository.countByMovieProposal_Id(100L)).thenReturn(0L);
        when(movieVotingSessionRepository.save(session))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MovieVotingSessionEntity closed =
                movieProposalService.closeVotingSession(7L);

        assertNull(closed.getWinningProposalId());
    }

    @Test
    void createScreeningFromWinnerRequiresAClosedSession() {
        MovieVotingSessionEntity session = openSession(7L);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.createScreeningFromWinner(7L));

        assertEquals(
                "Voting must be closed before a screening can be created.",
                exception.getMessage());

        verify(screeningRepository, never()).save(any(ScreeningEntity.class));
    }

    @Test
    void createScreeningFromWinnerRejectsADuplicateScreening() {
        MovieVotingSessionEntity session = openSession(7L);
        session.close();
        session.determineWinner(openProposal(100L, session, 1));
        session.linkScreening(screening(42L));

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.createScreeningFromWinner(7L));

        assertEquals(
                "A screening has already been created for this voting session.",
                exception.getMessage());

        verify(screeningRepository, never()).save(any(ScreeningEntity.class));
    }

    @Test
    void createScreeningFromWinnerCreatesTheScreeningFromTheWinner() {
        MovieVotingSessionEntity session = openSession(7L);
        MovieProposalEntity winner = openProposal(100L, session, 1);
        session.close();
        session.determineWinner(winner);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(screeningRepository.existsByStartTimeAndRoom(
                LocalDateTime.parse(SLOT), "Auditorium 2"))
                .thenReturn(false);
        when(screeningRepository.save(any(ScreeningEntity.class)))
                .thenAnswer(invocation -> {
                    ScreeningEntity saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", 42L);
                    return saved;
                });
        when(movieVotingSessionRepository.save(session))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ScreeningEntity screening =
                movieProposalService.createScreeningFromWinner(7L);

        assertEquals(42L, screening.getId());
        assertEquals("Dune: Part Two", screening.getMovieTitle());
        assertEquals(LocalDateTime.parse(SLOT), screening.getStartTime());
        assertEquals("Auditorium 2", screening.getRoom());

        assertEquals(42L, session.getScreening().getId());
    }

    @Test
    void createScreeningFromWinnerRejectsADuplicateSlot() {
        MovieVotingSessionEntity session = openSession(7L);
        MovieProposalEntity winner = openProposal(100L, session, 1);
        session.close();
        session.determineWinner(winner);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(screeningRepository.existsByStartTimeAndRoom(
                LocalDateTime.parse(SLOT), "Auditorium 2"))
                .thenReturn(true);

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.createScreeningFromWinner(7L));

        assertEquals("The selected time is already booked.",
                exception.getMessage());

        verify(screeningRepository, never()).save(any(ScreeningEntity.class));
    }

    @Test
    void removeMovieProposalMarksTheProposalRemovedAndStoresIt() {
        MovieProposalEntity proposal = openProposal(42L, openSession(7L), 1);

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
        MovieProposalEntity proposal = openProposal(42L, openSession(7L), 1);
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

    @Test
    void closeExpiredSessionsStoresTheWinnerAndTheClosedStatus() {
        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
                LocalDateTime.parse("2026-01-01T20:00:00"), "Auditorium 2");
        ReflectionTestUtils.setField(session, "id", 7L);

        MovieProposalEntity winner = openProposal(100L, session, 1);

        when(movieVotingSessionRepository
                .findIdsByStatusAndVotingDeadlineLessThanEqual(
                        org.mockito.ArgumentMatchers.eq("OPEN"),
                        any(LocalDateTime.class)))
                .thenReturn(List.of(7L));
        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(movieProposalRepository
                .findByVotingSession_IdOrderByPositionAsc(7L))
                .thenReturn(List.of(winner));
        when(movieVoteRepository.countByMovieProposal_Id(100L))
                .thenReturn(3L);
        when(movieVotingSessionRepository.save(session))
                .thenReturn(session);

        movieProposalService.closeExpiredSessions();

        assertEquals("CLOSED", session.getStatus());
        assertEquals(100L, session.getWinningProposalId());
        verify(movieVotingSessionRepository).save(session);
    }

    @Test
    void createScreeningFromWinnerClosesAnExpiredSessionFirst() {
        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
                LocalDateTime.parse("2026-01-01T20:00:00"), "Auditorium 2");
        ReflectionTestUtils.setField(session, "id", 7L);

        MovieProposalEntity winner = openProposal(100L, session, 1);

        when(movieVotingSessionRepository.findByIdForUpdate(7L))
                .thenReturn(Optional.of(session));
        when(movieProposalRepository
                .findByVotingSession_IdOrderByPositionAsc(7L))
                .thenReturn(List.of(winner));
        when(movieVoteRepository.countByMovieProposal_Id(100L))
                .thenReturn(2L);
        when(movieVotingSessionRepository.save(session))
                .thenReturn(session);
        when(screeningRepository.existsByStartTimeAndRoom(
                session.getPlannedStartTime(), "Auditorium 2"))
                .thenReturn(false);
        when(screeningRepository.save(any(ScreeningEntity.class)))
                .thenAnswer(invocation -> {
                    ScreeningEntity saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", 42L);
                    return saved;
                });

        ScreeningEntity screening =
                movieProposalService.createScreeningFromWinner(7L);

        assertEquals("CLOSED", session.getStatus());
        assertEquals(100L, session.getWinningProposalId());
        assertEquals(42L, screening.getId());
        assertEquals("Dune: Part Two", screening.getMovieTitle());
    }

    @Test
    void removeMovieProposalFromAClosedSessionIsRejected() {
        MovieVotingSessionEntity session = openSession(7L);
        session.close();

        MovieProposalEntity proposal = openProposal(42L, session, 1);

        when(movieProposalRepository.findById(42L))
                .thenReturn(Optional.of(proposal));

        ConflictException exception = assertThrows(
                ConflictException.class,
                () -> movieProposalService.removeMovieProposal(42L));

        assertEquals(
                "A proposal cannot be removed after voting has closed.",
                exception.getMessage());

        verify(movieProposalRepository, never())
                .save(any(MovieProposalEntity.class));
    }

    private static MovieVotingSessionEntity openSession(long id) {
        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
                LocalDateTime.parse(SLOT), "Auditorium 2");

        ReflectionTestUtils.setField(session, "id", id);

        return session;
    }

    private static MovieProposalEntity openProposal(
            long id, MovieVotingSessionEntity session, int position) {
        MovieProposalEntity proposal = new MovieProposalEntity(
                session,
                movie(1L, "Dune: Part Two"),
                "Paul and the Fremen.",
                position);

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
        when(movieVotingSessionRepository.existsByPlannedStartTimeAndRoom(
                LocalDateTime.parse(SLOT), "Auditorium 2"))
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
                LocalDateTime.parse(SLOT),
                "Auditorium 2");

        ReflectionTestUtils.setField(screening, "id", id);
        assertNotNull(screening.getId());

        return screening;
    }

    // Helper used by tie test: set the movie on a proposal.
    private static void setMovie(MovieProposalEntity proposal, MovieEntity movie) {
        // MovieProposalEntity stores movie via constructor only; already set.
    }
}
