package dk.via.cinema.service;

import dk.via.cinema.entity.ReservationEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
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
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

  @Test
  void reservationsOfAStudentAreFoundWithTheNormalisedEmail() {
    ScreeningEntity screening = screeningStartingAt(NOW.plusDays(1));

    when(reservationRepository.findByStudentEmailOrderByIdAsc("ada@via.dk"))
        .thenReturn(List.of(reservation(5L, screening, "A5")));

    List<ReservationEntity> found =
        reservationService.getReservationsForStudent("  Ada@VIA.dk ");

    assertEquals(1, found.size());
    assertEquals(5L, found.get(0).getId());
    assertEquals("A5", found.get(0).getSeatNumber());
    assertEquals("ada@via.dk", found.get(0).getStudentEmail());
    assertEquals("Dune: Part Two", found.get(0).getScreening().getMovieTitle());

    verify(reservationRepository)
        .findByStudentEmailOrderByIdAsc("ada@via.dk");
  }

  @Test
  void aStudentWithoutReservationsGetsAnEmptyList() {
    when(reservationRepository.findByStudentEmailOrderByIdAsc("grace@via.dk"))
        .thenReturn(List.of());

    assertTrue(
        reservationService.getReservationsForStudent("grace@via.dk").isEmpty());
  }

  @Test
  void reservationsAreNotLoadedForAnInvalidEmail() {
    assertThrows(
        InvalidRequestException.class,
        () -> reservationService.getReservationsForStudent("ada@via"));

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void cancellingAnExistingReservationDeletesItForThatStudent() {
    when(reservationRepository.removeByIdAndStudentEmail(5L, "ada@via.dk"))
        .thenReturn(1);

    reservationService.cancelReservation(5L, "  Ada@VIA.dk ");

    verify(reservationRepository).removeByIdAndStudentEmail(5L, "ada@via.dk");
  }

  @Test
  void cancellingAnotherStudentsReservationIsReportedAsNotFound() {
    // The delete matches the id and the student's address, so a reservation
    // owned by somebody else deletes nothing.
    when(reservationRepository.removeByIdAndStudentEmail(5L, "grace@via.dk"))
        .thenReturn(0);

    ResourceNotFoundException exception = assertThrows(
        ResourceNotFoundException.class,
        () -> reservationService.cancelReservation(5L, "grace@via.dk"));

    assertEquals(
        ReservationService.RESERVATION_NOT_FOUND_MESSAGE,
        exception.getMessage());

    verify(reservationRepository).removeByIdAndStudentEmail(5L, "grace@via.dk");
  }

  @Test
  void cancellingAReservationThatDoesNotExistIsReportedAsNotFound() {
    when(reservationRepository.removeByIdAndStudentEmail(99L, "ada@via.dk"))
        .thenReturn(0);

    assertThrows(
        ResourceNotFoundException.class,
        () -> reservationService.cancelReservation(99L, "ada@via.dk"));
  }

  @Test
  void cancellingWithAnInvalidReservationIdIsRejected() {
    assertThrows(
        InvalidRequestException.class,
        () -> reservationService.cancelReservation(0L, "ada@via.dk"));

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void cancellingWithAnInvalidEmailIsRejected() {
    assertThrows(
        InvalidRequestException.class,
        () -> reservationService.cancelReservation(5L, "ada@via"));

    verifyNoInteractions(reservationRepository);
  }

  private static ReservationEntity reservation(
      long id,
      ScreeningEntity screening,
      String seatNumber) {
    ReservationEntity entity = new ReservationEntity(
        screening, seatNumber, "Ada", "Lovelace", "ada@via.dk");
    ReflectionTestUtils.setField(entity, "id", id);
    return entity;
  }

  private static ScreeningEntity screeningStartingAt(LocalDateTime startTime) {
    ScreeningEntity entity =
        new ScreeningEntity("Dune: Part Two", startTime, "Sal 2");

    ReflectionTestUtils.setField(entity, "id", 10L);

    return entity;
  }
}
