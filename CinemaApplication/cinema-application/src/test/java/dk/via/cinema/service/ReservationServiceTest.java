package dk.via.cinema.service;

import dk.via.cinema.entity.ReservationEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.ScreeningUnavailableException;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Business rules of reservations, with a fixed clock so "now" never depends on
 * the moment the test runs.
 */
@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

  /** The instant the fixed clock in setUp() reports. */
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 5, 1, 18, 0);

  @Mock
  private ScreeningRepository screeningRepository;

  @Mock
  private ReservationRepository reservationRepository;

  private ReservationService reservationService;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(
        NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    reservationService = new ReservationService(
        screeningRepository, reservationRepository, clock);
  }

  @Test
  void reservationIsAllowedWhenTheScreeningStartsInTheFuture() {
    ScreeningEntity screening = screeningStartingAt(NOW.plusMinutes(1));

    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening));
    when(reservationRepository.save(any(ReservationEntity.class)))
        .thenAnswer(invocation -> {
          ReservationEntity entity = invocation.getArgument(0);
          ReflectionTestUtils.setField(entity, "id", 77L);
          return entity;
        });

    ReservationEntity saved = reservationService.createReservation(
        10L, "A5", "Ada", "Lovelace", "ada@via.dk");

    assertNotNull(saved.getId());
    assertEquals(77L, saved.getId());
    assertEquals("A5", saved.getSeatNumber());

    verify(reservationRepository).save(any(ReservationEntity.class));
  }

  @Test
  void reservationIsRejectedWhenTheScreeningAlreadyStarted() {
    ScreeningEntity screening = screeningStartingAt(NOW.minusMinutes(1));

    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening));

    ScreeningUnavailableException exception = assertThrows(
        ScreeningUnavailableException.class,
        () -> reservationService.createReservation(
            10L, "A5", "Ada", "Lovelace", "ada@via.dk"));

    assertEquals(
        ReservationService.SCREENING_STARTED_MESSAGE, exception.getMessage());

    // The rejection happens before the duplicate checks and before the insert,
    // so no reservation row can be created.
    verifyNoInteractions(reservationRepository);
  }

  @Test
  void reservationIsRejectedWhenTheScreeningStartsExactlyNow() {
    // Only a start time strictly in the future is bookable, so the current
    // second is already too late.
    ScreeningEntity screening = screeningStartingAt(NOW);

    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening));

    assertThrows(
        ScreeningUnavailableException.class,
        () -> reservationService.createReservation(
            10L, "A5", "Ada", "Lovelace", "ada@via.dk"));

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void duplicateSeatIsStillRejectedForAFutureScreening() {
    ScreeningEntity screening = screeningStartingAt(NOW.plusHours(2));

    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(true);

    ConflictException exception = assertThrows(
        ConflictException.class,
        () -> reservationService.createReservation(
            10L, "A5", "Ada", "Lovelace", "ada@via.dk"));

    assertEquals(
        "Seat A5 is already reserved for this screening.",
        exception.getMessage());

    verify(reservationRepository, never()).save(any(ReservationEntity.class));
  }

  private static ScreeningEntity screeningStartingAt(LocalDateTime startTime) {
    ScreeningEntity entity =
        new ScreeningEntity("Dune: Part Two", startTime, "Sal 2");

    ReflectionTestUtils.setField(entity, "id", 10L);

    return entity;
  }
}
