package dk.via.cinema.service;

import dk.via.cinema.entity.ReservationEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.exception.ScreeningUnavailableException;
import dk.via.cinema.repository.ReservationRepository;
import dk.via.cinema.repository.ScreeningRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reservation business logic: creating, listing and cancelling reservations
 * and the rules around them (normalisation, duplicate protection, and the
 * cutoff that closes a screening once it has started).
 *
 * <p>The gRPC endpoint only calls these methods and maps the exceptions to
 * gRPC status codes.</p>
 */
@Service
public class ReservationService {

  private static final Logger log =
      LoggerFactory.getLogger(ReservationService.class);

  /** Matches the validation the C# API applies, so both layers agree. */
  private static final Pattern STUDENT_EMAIL_PATTERN =
      Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  /** Length of the VARCHAR(255) columns in the reservations table. */
  private static final int MAX_TEXT_LENGTH = 255;

  /**
   * Explanation shown to the student when the screening can no longer be
   * booked. It is sent to the caller unchanged and contains nothing internal.
   */
  public static final String SCREENING_STARTED_MESSAGE =
      "Reservations are closed because the screening has already started "
          + "or passed.";

  /**
   * Returned for an unknown reservation and for one owned by another student,
   * so the endpoint does not reveal which reservation ids exist.
   */
  public static final String RESERVATION_NOT_FOUND_MESSAGE =
      "The reservation does not exist or is no longer active.";

  private final ScreeningRepository screeningRepository;
  private final ReservationRepository reservationRepository;
  private final Clock clock;

  public ReservationService(
      ScreeningRepository screeningRepository,
      ReservationRepository reservationRepository,
      Clock clock) {
    this.screeningRepository = screeningRepository;
    this.reservationRepository = reservationRepository;
    this.clock = clock;
  }

  /**
   * Creates one reservation after checking the request, the screening's start
   * time and the existing reservations of that screening.
   *
   * @throws InvalidRequestException      when a field is empty or invalid
   * @throws ResourceNotFoundException    when the screening does not exist
   * @throws ScreeningUnavailableException when the screening has started
   * @throws ConflictException            when the seat or the student already
   *                                      has a reservation for the screening
   */
  public ReservationEntity createReservation(
      long screeningId,
      String rawSeatNumber,
      String rawFirstName,
      String rawLastName,
      String rawStudentEmail) {

    // Seat labels are a row letter and a number ("A5"). Upper-casing keeps
    // "a5" from becoming a second reservation for the same physical seat.
    String seatNumber = rawSeatNumber.trim().toUpperCase(Locale.ROOT);
    String firstName = rawFirstName.trim();
    String lastName = rawLastName.trim();

    // Emails are compared case-insensitively, so the trimmed lower-case form
    // is what gets checked, stored and returned.
    String studentEmail = rawStudentEmail.trim().toLowerCase(Locale.ROOT);

    validateNewReservation(
        screeningId, seatNumber, firstName, lastName, studentEmail);

    ScreeningEntity screening = loadScreening(screeningId);

    // A screening that has started can no longer be booked. This runs before
    // the duplicate checks and before the insert, so no reservation reaches
    // the database for a screening that is already running or over.
    ensureScreeningHasNotStarted(screening);

    try {
      // Fast feedback for the common cases. Neither check is a guarantee:
      // two simultaneous requests can both pass them, so the inserts still
      // rely on the unique constraints.
      if (reservationRepository.existsByScreening_IdAndSeatNumber(
          screeningId, seatNumber)) {
        throw new ConflictException(seatTakenMessage(seatNumber));
      }

      if (reservationRepository.existsByScreening_IdAndStudentEmail(
          screeningId, studentEmail)) {
        throw new ConflictException(studentAlreadyReservedMessage(studentEmail));
      }

      return reservationRepository.save(
          new ReservationEntity(
              screening, seatNumber, firstName, lastName, studentEmail));

    } catch (DataIntegrityViolationException exception) {
      // Another request took the seat or reserved for the same student
      // between this request's checks and its insert, and a unique constraint
      // refused the row. That is a duplicate, not a server fault.
      log.warn("Reservation for screening {} seat {} and student {} was "
              + "rejected by a database constraint",
          screeningId, seatNumber, studentEmail, exception);

      throw new ConflictException(
          duplicateMessage(screeningId, seatNumber, studentEmail));
    }
  }

  /**
   * All reservations of one screening, oldest first.
   *
   * @throws InvalidRequestException   when the id is not a positive number
   * @throws ResourceNotFoundException when the screening does not exist
   */
  public List<ReservationEntity> getReservationsForScreening(long screeningId) {

    if (screeningId <= 0) {
      throw new InvalidRequestException(
          "screeningId must be the id of an existing screening.");
    }

    if (!screeningRepository.existsById(screeningId)) {
      throw new ResourceNotFoundException(
          "Screening " + screeningId + " does not exist.");
    }

    return reservationRepository.findByScreening_IdOrderByIdAsc(screeningId);
  }

  /**
   * All reservations of one student, oldest first.
   *
   * @throws InvalidRequestException when the address is not a valid email
   */
  public List<ReservationEntity> getReservationsForStudent(
      String rawStudentEmail) {

    String studentEmail = rawStudentEmail.trim().toLowerCase(Locale.ROOT);

    if (!isValidEmail(studentEmail)) {
      throw new InvalidRequestException(
          "Student email must be a valid email address");
    }

    return reservationRepository.findByStudentEmailOrderByIdAsc(studentEmail);
  }

  /**
   * Deletes a reservation, but only when it belongs to the given student.
   *
   * @throws InvalidRequestException   when the id or the email is invalid
   * @throws ResourceNotFoundException when no matching reservation was deleted
   */
  public void cancelReservation(long reservationId, String rawStudentEmail) {

    String studentEmail = rawStudentEmail.trim().toLowerCase(Locale.ROOT);

    if (reservationId <= 0) {
      throw new InvalidRequestException(
          "Reservation ID must be greater than zero.");
    }

    if (!isValidEmail(studentEmail)) {
      throw new InvalidRequestException(
          "studentEmail must be a valid email address.");
    }

    // One statement that matches the id and the student's address, so another
    // request cannot slip in between the ownership check and the delete, and a
    // reservation owned by somebody else is never deleted.
    int deletedCount = reservationRepository
        .removeByIdAndStudentEmail(reservationId, studentEmail);

    if (deletedCount == 0) {
      throw new ResourceNotFoundException(RESERVATION_NOT_FOUND_MESSAGE);
    }
  }

  /**
   * A reservation is allowed only while the screening's start date and time is
   * strictly in the future, so a screening that starts this exact minute is
   * already closed.
   */
  private void ensureScreeningHasNotStarted(ScreeningEntity screening) {

    LocalDateTime now = LocalDateTime.now(clock);

    if (!screening.getStartTime().isAfter(now)) {
      throw new ScreeningUnavailableException(SCREENING_STARTED_MESSAGE);
    }
  }

  private ScreeningEntity loadScreening(long screeningId) {
    return screeningRepository.findById(screeningId)
        .orElseThrow(() -> new ResourceNotFoundException(
            "Screening " + screeningId + " does not exist."));
  }

  private static void validateNewReservation(
      long screeningId,
      String seatNumber,
      String firstName,
      String lastName,
      String studentEmail) {

    if (screeningId <= 0) {
      throw new InvalidRequestException(
          "screeningId must be the id of an existing screening.");
    }

    if (seatNumber.isEmpty()) {
      throw new InvalidRequestException("seatNumber must not be empty.");
    }

    if (firstName.isEmpty() || firstName.length() > MAX_TEXT_LENGTH) {
      throw new InvalidRequestException(
          "firstName must be 1 to " + MAX_TEXT_LENGTH + " characters.");
    }

    if (lastName.isEmpty() || lastName.length() > MAX_TEXT_LENGTH) {
      throw new InvalidRequestException(
          "lastName must be 1 to " + MAX_TEXT_LENGTH + " characters.");
    }

    if (!isValidEmail(studentEmail)) {
      throw new InvalidRequestException(
          "studentEmail must be a valid email address.");
    }
  }

  private static boolean isValidEmail(String studentEmail) {
    return studentEmail.length() <= MAX_TEXT_LENGTH
        && STUDENT_EMAIL_PATTERN.matcher(studentEmail).matches();
  }

  /**
   * Best guess at what the failed insert collided with. Reading the current
   * state is a convenience only: the insert already failed, so a failed lookup
   * must not change the outcome.
   */
  private String duplicateMessage(
      long screeningId,
      String seatNumber,
      String studentEmail) {

    try {
      if (reservationRepository.existsByScreening_IdAndStudentEmail(
          screeningId, studentEmail)) {
        return studentAlreadyReservedMessage(studentEmail);
      }

      if (reservationRepository.existsByScreening_IdAndSeatNumber(
          screeningId, seatNumber)) {
        return seatTakenMessage(seatNumber);
      }
    } catch (Exception exception) {
      log.warn("Could not tell which constraint rejected the reservation",
          exception);
    }

    return seatTakenMessage(seatNumber) + " "
        + studentAlreadyReservedMessage(studentEmail);
  }

  private static String seatTakenMessage(String seatNumber) {
    return "Seat " + seatNumber + " is already reserved for this screening.";
  }

  private static String studentAlreadyReservedMessage(String studentEmail) {
    return "The student " + studentEmail
        + " already has a reservation for this screening.";
  }
}
