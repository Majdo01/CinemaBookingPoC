package dk.via.cinema.repository;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema_application.CinemaApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the schema that V5-V8 produce: proposals keep their order, several
 * screening slots can have an OPEN session at the same time, one slot can still
 * only have one session, and a proposal references a catalogue movie. Every
 * test runs in a transaction that is rolled back afterwards, so no data is left
 * behind.
 */
@SpringBootTest(classes = CinemaApplication.class)
@Transactional
class MovieProposalRepositoryTest {

    @Autowired
    private MovieProposalRepository movieProposalRepository;

    @Autowired
    private MovieVotingSessionRepository movieVotingSessionRepository;

    @Autowired
    private ScreeningRepository screeningRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Test
    void shouldReadTheProposalsOfASessionInPublicationOrder() {
        ScreeningEntity screening = screeningRepository.save(
                new ScreeningEntity(
                        "Test Movie",
                        LocalDateTime.of(2026, 12, 10, 18, 30),
                        "Auditorium 2"));

        MovieVotingSessionEntity session = movieVotingSessionRepository.save(
                new MovieVotingSessionEntity(screening));

        movieProposalRepository.saveAll(List.of(
                new MovieProposalEntity(session, movie("Repo Third"), "c", 3),
                new MovieProposalEntity(session, movie("Repo First"), "a", 1),
                new MovieProposalEntity(session, movie("Repo Second"), "b", 2)
        ));

        movieProposalRepository.flush();

        List<MovieProposalEntity> stored =
                movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(
                        session.getId());

        assertEquals(3, stored.size());
        assertEquals("Repo First", stored.get(0).getMovieTitle());
        assertEquals(1, stored.get(0).getPosition());
        assertEquals("Repo Second", stored.get(1).getMovieTitle());
        assertEquals(2, stored.get(1).getPosition());
        assertEquals("Repo Third", stored.get(2).getMovieTitle());
        assertEquals(3, stored.get(2).getPosition());
    }

    @Test
    void shouldPersistTheCatalogueMovieOfAProposal() {
        ScreeningEntity screening = screeningRepository.save(
                new ScreeningEntity(
                        "Test Movie",
                        LocalDateTime.of(2026, 12, 10, 20, 30),
                        "Auditorium 2"));

        MovieVotingSessionEntity session = movieVotingSessionRepository.save(
                new MovieVotingSessionEntity(screening));

        MovieEntity dune = movie("Repo Dune");

        MovieProposalEntity stored = movieProposalRepository.saveAndFlush(
                new MovieProposalEntity(session, dune, "a", 1));

        assertNotNull(stored.getMovieId());
        assertEquals(dune.getId(), stored.getMovieId());
        assertEquals("Repo Dune", stored.getMovieTitle());
    }

    @Test
    void shouldAllowEveryScreeningSlotToHaveAnOpenSession() {
        ScreeningEntity afternoon = screeningRepository.save(
                new ScreeningEntity(
                        "Afternoon Movie",
                        LocalDateTime.of(2026, 12, 12, 14, 0),
                        "Auditorium 2"));

        ScreeningEntity evening = screeningRepository.save(
                new ScreeningEntity(
                        "Evening Movie",
                        LocalDateTime.of(2026, 12, 12, 20, 0),
                        "Auditorium 2"));

        MovieVotingSessionEntity afternoonSession =
                movieVotingSessionRepository.save(
                        new MovieVotingSessionEntity(afternoon));

        MovieVotingSessionEntity eveningSession =
                movieVotingSessionRepository.save(
                        new MovieVotingSessionEntity(evening));

        movieVotingSessionRepository.flush();

        assertNotNull(afternoonSession.getId());
        assertNotNull(eveningSession.getId());
        assertEquals("OPEN", afternoonSession.getStatus());
        assertEquals("OPEN", eveningSession.getStatus());

        // Both rows exist as OPEN sessions, which the V5 index forbade.
        List<Long> openSessionIds =
                movieVotingSessionRepository
                        .findByStatusOrderByScreening_StartTimeAsc("OPEN")
                        .stream()
                        .map(MovieVotingSessionEntity::getId)
                        .toList();

        assertTrue(openSessionIds.contains(afternoonSession.getId()));
        assertTrue(openSessionIds.contains(eveningSession.getId()));
    }

    @Test
    void shouldRejectASecondSessionForTheSameScreening() {
        ScreeningEntity screening = screeningRepository.save(
                new ScreeningEntity(
                        "Test Movie",
                        LocalDateTime.of(2026, 12, 13, 18, 30),
                        "Auditorium 2"));

        movieVotingSessionRepository.saveAndFlush(
                new MovieVotingSessionEntity(screening));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> movieVotingSessionRepository.saveAndFlush(
                        new MovieVotingSessionEntity(screening)));
    }

    @Test
    void shouldRejectTwoProposalsInTheSamePositionOfOneSession() {
        ScreeningEntity screening = screeningRepository.save(
                new ScreeningEntity(
                        "Test Movie",
                        LocalDateTime.of(2026, 12, 14, 18, 30),
                        "Auditorium 2"));

        MovieVotingSessionEntity session = movieVotingSessionRepository.saveAndFlush(
                new MovieVotingSessionEntity(screening));

        movieProposalRepository.saveAndFlush(
                new MovieProposalEntity(session, movie("Repo Pos A"), "a", 1));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> movieProposalRepository.saveAndFlush(
                        new MovieProposalEntity(session, movie("Repo Pos B"), "b", 1)));
    }

    @Test
    void shouldRejectTheSameMovieTwiceInOneSession() {
        ScreeningEntity screening = screeningRepository.save(
                new ScreeningEntity(
                        "Test Movie",
                        LocalDateTime.of(2026, 12, 15, 18, 30),
                        "Auditorium 2"));

        MovieVotingSessionEntity session = movieVotingSessionRepository.saveAndFlush(
                new MovieVotingSessionEntity(screening));

        MovieEntity repeated = movie("Repo Repeated");

        movieProposalRepository.saveAndFlush(
                new MovieProposalEntity(session, repeated, "a", 1));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> movieProposalRepository.saveAndFlush(
                        new MovieProposalEntity(session, repeated, "b", 2)));
    }

    private MovieEntity movie(String title) {
        return movieRepository.save(new MovieEntity(title));
    }
}
