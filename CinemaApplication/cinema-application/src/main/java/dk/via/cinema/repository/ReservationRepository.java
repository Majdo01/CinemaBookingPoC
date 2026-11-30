package dk.via.cinema.repository;

import dk.via.cinema.entity.ReservationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface ReservationRepository
    extends JpaRepository<ReservationEntity, Long> {

  /** All reservations of one screening, oldest first, for a stable response. */
  List<ReservationEntity> findByScreening_IdOrderByIdAsc(Long screeningId);

  /**
   * Cheap pre-check so a taken seat is rejected without touching the database
   * write path. The unique constraint on (screening_id, seat_number) is still
   * what makes a duplicate reservation impossible.
   */
  boolean existsByScreening_IdAndSeatNumber(Long screeningId, String seatNumber);

  /**
   * A student may hold only one seat per screening. Pass the normalised
   * (trimmed, lower-case) address; the unique constraint on
   * (screening_id, student_email) is the final protection.
   */
  boolean existsByScreening_IdAndStudentEmail(Long screeningId, String studentEmail);

  /**
   * Deletes a reservation by its ID and returns the number of deleted records.
   */
  @Transactional
  long removeById(Long reservationId);


  List<ReservationEntity> findByStudentEmailOrderByIdAsc(String studentEmail);

  @Transactional
  long removeByIdAndStudentEmail(
          Long reservationId,
          String studentEmail);
}
