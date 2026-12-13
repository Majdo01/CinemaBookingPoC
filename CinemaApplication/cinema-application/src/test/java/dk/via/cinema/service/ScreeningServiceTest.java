package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import dk.via.cinema.repository.ReservationRepository;
import dk.via.cinema.repository.ScreeningRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScreeningServiceTest {

    @Mock
    private ScreeningRepository screeningRepository;

    @Mock
    private MovieService movieService;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private MovieVotingSessionRepository movieVotingSessionRepository;

    @Mock
    private ScreeningSlotLock screeningSlotLock;

    private ScreeningService screeningService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(
            LocalDateTime.of(2026, 1, 1, 10, 0)
                .toInstant(ZoneOffset.UTC),
            ZoneOffset.UTC);

        screeningService = new ScreeningService(
            screeningRepository,
            movieService,
            reservationRepository,
            clock,
            movieVotingSessionRepository,
            screeningSlotLock);
    }

    @Test
    void createScreeningRejectsASlotWithAnOpenVotingSession() {
        when(movieService.requireMovie(1L))
            .thenReturn(movie(1L, "Movie"));
        when(screeningRepository.existsByStartTimeAndRoom(
            LocalDateTime.of(2026, 2, 1, 19, 0), "Auditorium 2"))
            .thenReturn(false);
        when(movieVotingSessionRepository
            .existsByPlannedStartTimeAndRoomAndStatus(
                LocalDateTime.of(2026, 2, 1, 19, 0),
                "Auditorium 2",
                "OPEN"))
            .thenReturn(true);

        ConflictException exception = assertThrows(
            ConflictException.class,
            () -> screeningService.createScreening(
                1L, "2026-02-01T19:00:00", "Auditorium 2"));

        assertEquals(
            "An open voting session is planned for this screening slot.",
            exception.getMessage());

        verify(screeningRepository, never()).save(any(ScreeningEntity.class));
    }

    @Test
    void createScreeningStillWorksForASlotWithoutAVotingSession() {
        MovieEntity movie = movie(1L, "Movie");

        when(movieService.requireMovie(1L)).thenReturn(movie);
        when(screeningRepository.existsByStartTimeAndRoom(
            LocalDateTime.of(2026, 2, 1, 19, 0), "Auditorium 2"))
            .thenReturn(false);
        when(movieVotingSessionRepository
            .existsByPlannedStartTimeAndRoomAndStatus(
                LocalDateTime.of(2026, 2, 1, 19, 0),
                "Auditorium 2",
                "OPEN"))
            .thenReturn(false);
        when(screeningRepository.save(any(ScreeningEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        ScreeningEntity screening = screeningService.createScreening(
            1L, "2026-02-01T19:00:00", "Auditorium 2");

        assertEquals("Movie", screening.getMovieTitle());
        assertEquals(LocalDateTime.of(2026, 2, 1, 19, 0),
            screening.getStartTime());
    }

    @Test
    void cancelScreeningKeepsTheClosedVotingSessionAndClearsTheLink() {
        ScreeningEntity screening = screening(42L, 1L);

        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
            LocalDateTime.of(2026, 2, 1, 19, 0), "Auditorium 2");
        ReflectionTestUtils.setField(session, "id", 7L);
        session.close();
        session.linkScreening(screening);

        when(screeningRepository.findById(42L))
            .thenReturn(Optional.of(screening));
        when(reservationRepository.existsByScreening_Id(42L))
            .thenReturn(false);
        when(movieVotingSessionRepository.findByScreening_Id(42L))
            .thenReturn(Optional.of(session));

        screeningService.cancelScreening(42L);

        assertNull(session.getScreening());
        assertEquals("CLOSED", session.getStatus());
        verify(movieVotingSessionRepository).save(session);
        verify(screeningRepository).delete(screening);
    }

    @Test
    void cancelScreeningStillRejectsAnOpenVotingSession() {
        ScreeningEntity screening = screening(42L, 1L);

        MovieVotingSessionEntity session = new MovieVotingSessionEntity(
            LocalDateTime.of(2026, 2, 1, 19, 0), "Auditorium 2");
        session.linkScreening(screening);

        when(screeningRepository.findById(42L))
            .thenReturn(Optional.of(screening));
        when(reservationRepository.existsByScreening_Id(42L))
            .thenReturn(false);
        when(movieVotingSessionRepository.findByScreening_Id(42L))
            .thenReturn(Optional.of(session));

        ConflictException exception = assertThrows(
            ConflictException.class,
            () -> screeningService.cancelScreening(42L));

        assertEquals("Screening has an open voting session.",
            exception.getMessage());

        verify(screeningRepository, never()).delete(any(ScreeningEntity.class));
    }

    private static ScreeningEntity screening(long id, long movieId) {
        ScreeningEntity screening = new ScreeningEntity(
            movie(movieId, "Movie"),
            LocalDateTime.of(2026, 2, 1, 19, 0),
            "Auditorium 2");
        ReflectionTestUtils.setField(screening, "id", id);
        return screening;
    }

    private static MovieEntity movie(long id, String title) {
        MovieEntity movie = new MovieEntity(title);
        ReflectionTestUtils.setField(movie, "id", id);
        return movie;
    }
}
