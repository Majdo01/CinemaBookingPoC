package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVoteEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.repository.MovieProposalRepository;
import dk.via.cinema.repository.MovieVoteRepository;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;

/**
 * Publishing proposals for several screening slots means several voting
 * sessions can be OPEN. This test keeps the existing student voting code
 * working with that, and checks that a vote stays attached to the proposal -
 * and therefore to the catalogue movie - it was cast for.
 */
@ExtendWith(MockitoExtension.class)
class MovieVoteServiceTest {

    @Mock
    private MovieVoteRepository movieVoteRepository;

    @Mock
    private MovieProposalRepository movieProposalRepository;

    @Mock
    private MovieVotingSessionRepository movieVotingSessionRepository;

    private MovieVoteService movieVoteService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
            LocalDateTime.of(2026, 1, 1, 10, 0)
                .toInstant(ZoneOffset.UTC),
            ZoneOffset.UTC);

        movieVoteService = new MovieVoteService(
            movieVoteRepository,
            movieProposalRepository,
            movieVotingSessionRepository,
            clock);
    }

    @Test
    void getOpenMovieProposalsReturnsTheProposalsOfEveryOpenSession() {
        MovieVotingSessionEntity afternoon = session(1L, 14);
        MovieVotingSessionEntity evening = session(2L, 20);

        when(movieVotingSessionRepository
                .findByStatusOrderByScreening_StartTimeAsc("OPEN"))
                .thenReturn(List.of(afternoon, evening));

        when(movieVotingSessionRepository.existsById(1L)).thenReturn(true);
        when(movieVotingSessionRepository.existsById(2L)).thenReturn(true);

        when(movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(1L))
                .thenReturn(List.of(proposal(10L, afternoon,
                        movie(1L, "Dune: Part Two"), 1)));

        when(movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(2L))
                .thenReturn(List.of(proposal(20L, evening,
                        movie(2L, "Oppenheimer"), 1)));

        when(movieVoteRepository.countByMovieProposal_Id(10L)).thenReturn(2L);
        when(movieVoteRepository.countByMovieProposal_Id(20L)).thenReturn(0L);

        List<MovieVoteService.VotingResult> results =
                movieVoteService.getOpenMovieProposals();

        assertEquals(2, results.size());

        assertEquals(10L, results.get(0).proposalId());
        assertEquals(1L, results.get(0).votingSessionId());
        assertEquals(1L, results.get(0).movieId());
        assertEquals("Dune: Part Two", results.get(0).movieTitle());
        assertEquals(2L, results.get(0).voteCount());

        assertEquals(20L, results.get(1).proposalId());
        assertEquals(2L, results.get(1).votingSessionId());
        assertEquals(2L, results.get(1).movieId());
        assertEquals("Oppenheimer", results.get(1).movieTitle());
        assertEquals(0L, results.get(1).voteCount());
    }

    @Test
    void getOpenMovieProposalsWithoutAnOpenSessionReportsNotFound() {
        when(movieVotingSessionRepository
                .findByStatusOrderByScreening_StartTimeAsc("OPEN"))
                .thenReturn(List.of());

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class,
                () -> movieVoteService.getOpenMovieProposals());

        assertEquals("No open voting session available.", exception.getMessage());
    }

    @Test
    void submitVoteStoresTheVoteAgainstTheSelectedProposal() {
        MovieVotingSessionEntity afternoon = session(1L, 14);
        MovieProposalEntity dune = proposal(10L, afternoon,
                movie(1L, "Dune: Part Two"), 1);

        when(movieProposalRepository.findById(10L)).thenReturn(Optional.of(dune));
        when(movieVoteRepository.existsByVotingSession_IdAndStudentEmail(
                1L, "ada@via.dk")).thenReturn(false);
        when(movieVotingSessionRepository.existsById(1L)).thenReturn(true);
        when(movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(1L))
                .thenReturn(List.of(dune));
        when(movieVoteRepository.countByMovieProposal_Id(10L)).thenReturn(1L);

        List<MovieVoteService.VotingResult> results =
                movieVoteService.submitVote(10L, "  Ada@VIA.dk  ");

        assertEquals(1, results.size());
        assertEquals(10L, results.get(0).proposalId());
        assertEquals(1L, results.get(0).movieId());
        assertEquals("Dune: Part Two", results.get(0).movieTitle());
        assertEquals(1L, results.get(0).voteCount());

        ArgumentCaptor<MovieVoteEntity> captor =
                ArgumentCaptor.forClass(MovieVoteEntity.class);

        verify(movieVoteRepository).saveAndFlush(captor.capture());

        assertSame(dune, captor.getValue().getMovieProposal());
        assertEquals("ada@via.dk", captor.getValue().getStudentEmail());
        assertSame(afternoon, captor.getValue().getVotingSession());
    }

    private static MovieVotingSessionEntity session(long id, int hour) {
        ScreeningEntity screening = new ScreeningEntity(
                "Dune: Part Two",
                LocalDateTime.of(2026, 12, 12, hour, 0),
                "Auditorium 2");

        ReflectionTestUtils.setField(screening, "id", id);

        MovieVotingSessionEntity session = new MovieVotingSessionEntity(screening);
        ReflectionTestUtils.setField(session, "id", id);

        return session;
    }

    private static MovieEntity movie(long id, String title) {
        MovieEntity movie = new MovieEntity(title);
        ReflectionTestUtils.setField(movie, "id", id);
        return movie;
    }

    private static MovieProposalEntity proposal(
            long id,
            MovieVotingSessionEntity session,
            MovieEntity movie,
            int position) {

        MovieProposalEntity proposal =
                new MovieProposalEntity(session, movie, "description", position);

        ReflectionTestUtils.setField(proposal, "id", id);

        return proposal;
    }
}
