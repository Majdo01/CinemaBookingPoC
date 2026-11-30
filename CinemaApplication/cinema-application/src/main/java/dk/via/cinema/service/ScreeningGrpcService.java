package dk.via.cinema.service;

import dk.via.cinema.entity.ReservationEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.grpc.*;
import dk.via.cinema.repository.ReservationRepository;
import dk.via.cinema.repository.ScreeningRepository;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class ScreeningGrpcService
    extends ScreeningServiceGrpc.ScreeningServiceImplBase {

  private static final Logger log =
      LoggerFactory.getLogger(ScreeningGrpcService.class);

  private static final String START_TIME_FORMAT_MESSAGE =
      "startTime must be a valid ISO-8601 local date-time, "
          + "for example 2026-12-05T21:00:00.";

  /** Matches the validation the C# API applies, so both layers agree. */
  private static final Pattern STUDENT_EMAIL_PATTERN =
      Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  /** Length of the VARCHAR(255) columns in the reservations table. */
  private static final int MAX_TEXT_LENGTH = 255;

  private final ScreeningRepository screeningRepository;
  private final ReservationRepository reservationRepository;

  public ScreeningGrpcService(
      ScreeningRepository screeningRepository,
      ReservationRepository reservationRepository) {
    this.screeningRepository = screeningRepository;
    this.reservationRepository = reservationRepository;
  }

  @Override
  public void listScreenings(
      EmptyRequest request,
      StreamObserver<ScreeningList> responseObserver) {

    try {
      ScreeningList.Builder result = ScreeningList.newBuilder();

      for (ScreeningEntity entity : screeningRepository.findAll()) {
        result.addScreenings(toProto(entity));
      }

      responseObserver.onNext(result.build());
      responseObserver.onCompleted();

    } catch (Exception exception) {
      log.error("Listing screenings failed", exception);
      responseObserver.onError(internal(
          "The screenings could not be loaded."));
    }
  }

  @Override
  public void createScreening(
      CreateScreeningRequest request,
      StreamObserver<CreateScreeningResponse> responseObserver) {

    String movieTitle = request.getMovieTitle().trim();
    String room = request.getRoom().trim();
    String startTimeValue = request.getStartTime().trim();

    if (movieTitle.isEmpty()) {
      reject(responseObserver, "movieTitle must not be empty.");
      return;
    }

    if (room.isEmpty()) {
      reject(responseObserver, "room must not be empty.");
      return;
    }

    if (startTimeValue.isEmpty()) {
      reject(responseObserver, START_TIME_FORMAT_MESSAGE);
      return;
    }

    LocalDateTime startTime;

    try {
      startTime = LocalDateTime.parse(startTimeValue);
    } catch (DateTimeParseException exception) {
      reject(responseObserver, START_TIME_FORMAT_MESSAGE);
      return;
    }

    try {
      ScreeningEntity savedEntity = screeningRepository.save(
          new ScreeningEntity(movieTitle, startTime, room));

      CreateScreeningResponse response = CreateScreeningResponse.newBuilder()
          .setSuccess(true)
          .setMessage("Screening created successfully.")
          .setScreening(toProto(savedEntity))
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (Exception exception) {
      // The client only receives a generic message; the cause stays in the log.
      log.error("Creating a screening failed", exception);
      responseObserver.onError(internal(
          "The screening could not be saved."));
    }
  }

  @Override
  public void createReservation(
      CreateReservationRequest request,
      StreamObserver<CreateReservationResponse> responseObserver) {

    long screeningId = request.getScreeningId();

    // Seat labels are a row letter and a number ("A5"). Upper-casing keeps
    // "a5" from becoming a second reservation for the same physical seat.
    String seatNumber = request.getSeatNumber()
        .trim()
        .toUpperCase(Locale.ROOT);

    String firstName = request.getFirstName().trim();
    String lastName = request.getLastName().trim();

    // Emails are compared case-insensitively, so the trimmed lower-case form
    // is what gets checked, stored and returned.
    String studentEmail = request.getStudentEmail()
        .trim()
        .toLowerCase(Locale.ROOT);

    if (screeningId <= 0) {
      invalidArgument(responseObserver,
          "screeningId must be the id of an existing screening.");
      return;
    }

    if (seatNumber.isEmpty()) {
      invalidArgument(responseObserver, "seatNumber must not be empty.");
      return;
    }

    if (firstName.isEmpty() || firstName.length() > MAX_TEXT_LENGTH) {
      invalidArgument(responseObserver,
          "firstName must be 1 to " + MAX_TEXT_LENGTH + " characters.");
      return;
    }

    if (lastName.isEmpty() || lastName.length() > MAX_TEXT_LENGTH) {
      invalidArgument(responseObserver,
          "lastName must be 1 to " + MAX_TEXT_LENGTH + " characters.");
      return;
    }

    if (studentEmail.length() > MAX_TEXT_LENGTH
        || !STUDENT_EMAIL_PATTERN.matcher(studentEmail).matches()) {
      invalidArgument(responseObserver,
          "studentEmail must be a valid email address.");
      return;
    }

    ScreeningEntity screening;

    try {
      screening = screeningRepository.findById(screeningId).orElse(null);
    } catch (Exception exception) {
      log.error("Loading screening {} for a reservation failed",
          screeningId, exception);
      responseObserver.onError(internal(
          "The screening could not be loaded."));
      return;
    }

    if (screening == null) {
      responseObserver.onError(Status.NOT_FOUND
          .withDescription("Screening " + screeningId + " does not exist.")
          .asRuntimeException());
      return;
    }

    try {
      // Fast feedback for the common cases. Neither check is a guarantee:
      // two simultaneous requests can both pass them, so the inserts still
      // rely on the unique constraints.
      if (reservationRepository.existsByScreening_IdAndSeatNumber(
          screeningId, seatNumber)) {
        responseObserver.onError(alreadyExists(
            seatTakenMessage(seatNumber)));
        return;
      }

      if (reservationRepository.existsByScreening_IdAndStudentEmail(
          screeningId, studentEmail)) {
        responseObserver.onError(alreadyExists(
            studentAlreadyReservedMessage(studentEmail)));
        return;
      }

      ReservationEntity savedEntity = reservationRepository.save(
          new ReservationEntity(
              screening, seatNumber, firstName, lastName, studentEmail));

      CreateReservationResponse response = CreateReservationResponse
          .newBuilder()
          .setSuccess(true)
          .setMessage("Reservation created successfully.")
          .setReservation(toProto(savedEntity))
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (DataIntegrityViolationException exception) {
      // Another request took the seat or reserved for the same student
      // between this request's checks and its insert, and a unique constraint
      // refused the row. That is a duplicate, not a server fault.
      log.warn("Reservation for screening {} seat {} and student {} was "
              + "rejected by a database constraint",
          screeningId, seatNumber, studentEmail, exception);

      responseObserver.onError(alreadyExists(
          duplicateMessage(screeningId, seatNumber, studentEmail)));

    } catch (Exception exception) {
      // The client only receives a generic message; the cause stays in the log.
      log.error("Creating a reservation failed", exception);
      responseObserver.onError(internal(
          "The reservation could not be saved."));
    }
  }

  @Override
  public void getReservedSeats(
      ReservedSeatsRequest request,
      StreamObserver<ReservedSeatsResponse> responseObserver) {

    long screeningId = request.getScreeningId();

    if (screeningId <= 0) {
      invalidArgument(responseObserver,
          "screeningId must be the id of an existing screening.");
      return;
    }

    try {
      if (!screeningRepository.existsById(screeningId)) {
        responseObserver.onError(Status.NOT_FOUND
            .withDescription("Screening " + screeningId + " does not exist.")
            .asRuntimeException());
        return;
      }
    } catch (Exception exception) {
      log.error("Checking screening {} for its reserved seats failed",
          screeningId, exception);
      responseObserver.onError(internal(
          "The screening could not be loaded."));
      return;
    }

    try {
      ReservedSeatsResponse.Builder result = ReservedSeatsResponse.newBuilder();

      for (ReservationEntity entity : reservationRepository
          .findByScreening_IdOrderByIdAsc(screeningId)) {
        result.addReservations(toProto(entity));
      }

      responseObserver.onNext(result.build());
      responseObserver.onCompleted();

    } catch (Exception exception) {
      log.error("Loading the reserved seats of screening {} failed",
          screeningId, exception);
      responseObserver.onError(internal(
          "The reserved seats could not be loaded."));
    }
  }

  @Override
  public void getReservationsByEmail(GetReservationsByEmailRequest request,
                                     StreamObserver<GetReservationsByEmailResponse> responseObserver) {
    String studentEmail = request.getStudentEmail().trim().toLowerCase(Locale.ROOT);

    if (studentEmail.length() > MAX_TEXT_LENGTH || !STUDENT_EMAIL_PATTERN.matcher(studentEmail).matches())
    {
      invalidArgument(responseObserver, "Student email must be a valid email address");
      return;
    }
    try {
        GetReservationsByEmailResponse.Builder result = GetReservationsByEmailResponse.newBuilder();

        for (ReservationEntity entity: reservationRepository.findByStudentEmailOrderByIdAsc(studentEmail))
        {
          ReservationDetails details = ReservationDetails.newBuilder().setReservation(toProto(entity)).setScreening(toProto(entity.getScreening()))
                  .build();

          result.addReservations(details);
        }

        responseObserver.onNext(result.build());
        responseObserver.onCompleted();
    }
    catch (Exception exception)
    {
      log.error("Loading student reservations failed", exception);

      responseObserver.onError(internal("The reservations could not be loaded"));
    }


  }


  public void cancelReservation(CancelReservationRequest request, StreamObserver<CancelReservationResponse> responseObserver)
  {
    long reservationId = request.getReservationId();

    String studentEmail = request.getStudentEmail().trim().toLowerCase(Locale.ROOT);

    if (reservationId<=0)
    {
      invalidArgument(responseObserver, "Reservation ID must be greater than zero.");
      return;
    }

    if (studentEmail.length() > MAX_TEXT_LENGTH
            || !STUDENT_EMAIL_PATTERN.matcher(studentEmail).matches()) {

      invalidArgument(responseObserver,
              "studentEmail must be a valid email address.");
      return;
    }

    try{
      long deletedCount = reservationRepository.removeByIdAndStudentEmail(reservationId,studentEmail);

      if (deletedCount == 0)
      {
        responseObserver.onError(Status.NOT_FOUND.withDescription("The reservation does not exist or no longer available.")
                .asRuntimeException());
        return;
      }

      CancelReservationResponse response =
              CancelReservationResponse.newBuilder()
                      .setSuccess(true)
                      .setMessage("Reservation cancelled successfully.")
                      .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();
    }
    catch (DataAccessResourceFailureException exception)
    {
      log.error("Database unavailable during cancellation", exception);

      responseObserver.onError(Status.UNAVAILABLE.withDescription("The reservation could not be cancelled. Please try again").asRuntimeException());
    }

    catch (Exception exception)
    {
      log.error("Cancelling reservation {} failed", reservationId, exception);

      responseObserver.onError(internal("The reservation could not be cancelled"));
    }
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

  private static Screening toProto(ScreeningEntity entity) {
    return Screening.newBuilder()
        .setId(entity.getId() == null ? 0L : entity.getId())
        .setMovieTitle(entity.getMovieTitle())
        .setStartTime(entity.getStartTime().toString())
        .setRoom(entity.getRoom())
        .build();
  }

  private static Reservation toProto(ReservationEntity entity) {
    Long screeningId = entity.getScreening() == null
        ? null
        : entity.getScreening().getId();

    return Reservation.newBuilder()
        .setId(entity.getId() == null ? 0L : entity.getId())
        .setScreeningId(screeningId == null ? 0L : screeningId)
        .setSeatNumber(entity.getSeatNumber())
        .setFirstName(entity.getFirstName())
        .setLastName(entity.getLastName())
        .setStudentEmail(entity.getStudentEmail())
        .build();
  }

  private static void reject(
      StreamObserver<CreateScreeningResponse> responseObserver,
      String description) {
    responseObserver.onError(Status.INVALID_ARGUMENT
        .withDescription(description)
        .asRuntimeException());
  }

  private static void invalidArgument(
      StreamObserver<?> responseObserver,
      String description) {
    responseObserver.onError(Status.INVALID_ARGUMENT
        .withDescription(description)
        .asRuntimeException());
  }

  private static RuntimeException alreadyExists(String description) {
    return Status.ALREADY_EXISTS
        .withDescription(description)
        .asRuntimeException();
  }

  private static RuntimeException internal(String description) {
    return Status.INTERNAL
        .withDescription(description)
        .asRuntimeException();
  }
}
