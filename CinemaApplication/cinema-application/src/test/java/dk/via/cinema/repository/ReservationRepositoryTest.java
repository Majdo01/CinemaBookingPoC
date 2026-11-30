package dk.via.cinema.repository;

import dk.via.cinema.entity.ReservationEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema_application.CinemaApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = CinemaApplication.class)
@Transactional
class ReservationRepositoryTest {

  @Autowired
  private ReservationRepository reservationRepository;

  @Autowired
  private ScreeningRepository screeningRepository;

  @Test
  void shouldReturnReservationDetails() {
    LocalDateTime startTime =
        LocalDateTime.of(2026, 12, 10, 18, 30);

    ScreeningEntity screening = screeningRepository.save(
        new ScreeningEntity("Test Movie", startTime, "Sal 1")
    );

    ReservationEntity reservation = reservationRepository.save(
        new ReservationEntity(screening, "A1", "Test", "Student", "test.student@via.dk")
    );

    ReservationEntity savedReservation =
        reservationRepository.findById(reservation.getId())
            .orElseThrow();

    assertEquals("Test Movie", savedReservation.getMovieTitle());
    assertEquals(startTime, savedReservation.getStartTime());
    assertEquals("A1", savedReservation.getSeatNumber());
  }

  @Test
  void shouldRemoveReservation() {
    ScreeningEntity screening = screeningRepository.save(
        new ScreeningEntity(
            "Test Movie",
            LocalDateTime.of(2026, 12, 10, 18, 30),
            "Sal 1"
        )
    );

    ReservationEntity reservation = reservationRepository.save(
        new ReservationEntity(screening, "A1", "Test", "Student", "test.student@via.dk")
    );

    Long reservationId = reservation.getId();

    long deletedCount =
        reservationRepository.removeById(reservationId);

    reservationRepository.flush();

    assertEquals(1L, deletedCount);
    assertFalse(reservationRepository.existsById(reservationId));

    assertFalse(
        reservationRepository.existsByScreening_IdAndSeatNumber(
            screening.getId(), "A1"
        )
    );

    ReservationEntity newReservation = reservationRepository.saveAndFlush(
        new ReservationEntity(screening, "A1", "Test", "Student", "test.student@via.dk")
    );

    assertNotNull(newReservation.getId());

    assertEquals(0L,
        reservationRepository.removeById(reservationId));
  }
}