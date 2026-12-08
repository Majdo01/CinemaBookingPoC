package dk.via.cinema.repository;

import dk.via.cinema.entity.ReservationEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface ReservationRepository
    extends JpaRepository<ReservationEntity, Long> {

  /** All reservations of one screening, oldest first, for a stable response. */
  List<ReservationEntity> findByScreening_IdOrderByIdAsc(Long screeningId);

  // Checks whether a screening has existing reservations.
  boolean existsByScreening_Id(Long screeningId);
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

  /**
   * Deletes a reservation only when it also belongs to the given student, and
   * returns the number of rows deleted. Both conditions are in the DELETE
   * itself, so a reservation owned by somebody else is never touched and a
   * repeated cancellation deletes nothing (and therefore reports 0).
   *
   * <p>Pass the normalised (trimmed, lower-case) address.</p>
   */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Transactional
  @Query("delete from ReservationEntity reservation "
      + "where reservation.id = :reservationId "
      + "and reservation.studentEmail = :studentEmail")
  int removeByIdAndStudentEmail(
      @Param("reservationId") Long reservationId,
      @Param("studentEmail") String studentEmail);
}
