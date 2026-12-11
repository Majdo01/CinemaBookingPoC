package dk.via.cinema.service;

import dk.via.cinema.entity.ReservationEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.exception.ScreeningUnavailableException;
import dk.via.cinema.grpc.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Service;


/**
 * The gRPC endpoint of the cinema service.
 *
 * <p>Its only jobs are: receive the request, delegate to
 * {@link ScreeningService} or {@link ReservationService}, convert the returned
 * entities into protobuf messages, and translate the exceptions those services
 * throw into gRPC status codes. Validation, the screening rules and all
 * database access live in the services.</p>
 *
 * <p>The proto defines a single {@code ScreeningService} with screening and
 * reservation RPCs, so this one endpoint still implements all of them; that
 * keeps the contract (and the C# client generated from it) unchanged.</p>
 */
@Service
public class ScreeningGrpcService
    extends ScreeningServiceGrpc.ScreeningServiceImplBase {

  private static final Logger log =
      LoggerFactory.getLogger(ScreeningGrpcService.class);

  private final ScreeningService screeningService;
  private final ReservationService reservationService;


  public ScreeningGrpcService(
      ScreeningService screeningService,
      ReservationService reservationService) {
    this.screeningService = screeningService;
    this.reservationService = reservationService;

  }

  @Override
  public void listScreenings(
      EmptyRequest request,
      StreamObserver<ScreeningList> responseObserver) {

    try {
      ScreeningList.Builder result = ScreeningList.newBuilder();

      for (ScreeningEntity entity : screeningService.listScreenings()) {
        result.addScreenings(toProto(entity));
      }

      responseObserver.onNext(result.build());
      responseObserver.onCompleted();

    } catch (Exception exception) {
      log.error("Listing screenings failed", exception);
      fail(responseObserver, internal("The screenings could not be loaded."));
    }
  }

  @Override
  public void createScreening(
      CreateScreeningRequest request,
      StreamObserver<CreateScreeningResponse> responseObserver) {

    try {
      ScreeningEntity savedEntity = screeningService.createScreening(
          request.getMovieId(),
          request.getStartTime(),
          request.getRoom());

      CreateScreeningResponse response = CreateScreeningResponse.newBuilder()
          .setSuccess(true)
          .setMessage("Screening created successfully.")
          .setScreening(toProto(savedEntity))
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, invalidArgument(exception.getMessage()));

    } catch (ConflictException exception) {
      fail(responseObserver, failedPrecondition(exception.getMessage()));

    } catch (Exception exception) {
      // The client only receives a generic message; the cause stays in the log.
      log.error("Creating a screening failed", exception);
      fail(responseObserver, internal("The screening could not be saved."));
    }
  }

  @Override
  public void updateScreening(
      UpdateScreeningRequest request,
      StreamObserver<UpdateScreeningResponse> responseObserver) {

    try {
      ScreeningEntity updatedEntity = screeningService.updateScreening(
          request.getScreeningId(),
          request.getMovieId(),
          request.getStartTime());

      UpdateScreeningResponse response = UpdateScreeningResponse.newBuilder()
          .setSuccess(true)
          .setMessage("Screening updated successfully.")
          .setScreening(toProto(updatedEntity))
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, invalidArgument(exception.getMessage()));

    } catch (ResourceNotFoundException exception) {
      fail(responseObserver, notFound(exception.getMessage()));

    } catch (ConflictException exception) {
      fail(responseObserver, failedPrecondition(exception.getMessage()));

    } catch (Exception exception) {
      log.error("Updating a screening failed", exception);
      fail(responseObserver, internal("The screening could not be updated."));
    }
  }

  @Override
  public void cancelScreening(
      CancelScreeningRequest request,
      StreamObserver<CancelScreeningResponse> responseObserver) {

    try {
      screeningService.cancelScreening(request.getScreeningId());

      CancelScreeningResponse response =
          CancelScreeningResponse.newBuilder()
              .setSuccess(true)
              .setMessage("Screening cancelled successfully.")
              .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, invalidArgument(exception.getMessage()));

    } catch (ResourceNotFoundException exception) {
      fail(responseObserver, notFound(exception.getMessage()));

    } catch (ConflictException exception) {
      fail(responseObserver, failedPrecondition(exception.getMessage()));

    } catch (Exception exception) {
      log.error("Cancelling a screening failed", exception);
      fail(responseObserver, internal("The screening could not be cancelled."));
    }
  }


  @Override
  public void createReservation(
      CreateReservationRequest request,
      StreamObserver<CreateReservationResponse> responseObserver) {

    try {
      ReservationEntity savedEntity = reservationService.createReservation(
          request.getScreeningId(),
          request.getSeatNumber(),
          request.getFirstName(),
          request.getLastName(),
          request.getStudentEmail());

      CreateReservationResponse response = CreateReservationResponse
          .newBuilder()
          .setSuccess(true)
          .setMessage("Reservation created successfully.")
          .setReservation(toProto(savedEntity))
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, invalidArgument(exception.getMessage()));

    } catch (ResourceNotFoundException exception) {
      fail(responseObserver, notFound(exception.getMessage()));

    } catch (ConflictException exception) {
      fail(responseObserver, alreadyExists(exception.getMessage()));

    } catch (ScreeningUnavailableException exception) {
      // The screening exists but its start time has been reached: the request
      // is well formed and nothing is missing, the current state forbids it.
      fail(responseObserver, failedPrecondition(exception.getMessage()));

    } catch (Exception exception) {
      // The client only receives a generic message; the cause stays in the log.
      log.error("Creating a reservation failed", exception);
      fail(responseObserver, internal("The reservation could not be saved."));
    }
  }

  @Override
  public void getReservedSeats(
      ReservedSeatsRequest request,
      StreamObserver<ReservedSeatsResponse> responseObserver) {

    try {
      ReservedSeatsResponse.Builder result = ReservedSeatsResponse.newBuilder();

      for (ReservationEntity entity
          : reservationService.getReservationsForScreening(
              request.getScreeningId())) {
        result.addReservations(toProto(entity));
      }

      responseObserver.onNext(result.build());
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, invalidArgument(exception.getMessage()));

    } catch (ResourceNotFoundException exception) {
      fail(responseObserver, notFound(exception.getMessage()));

    } catch (Exception exception) {
      log.error("Loading the reserved seats of screening {} failed",
          request.getScreeningId(), exception);
      fail(responseObserver, internal("The reserved seats could not be loaded."));
    }
  }

  @Override
  public void getReservationsByEmail(
      GetReservationsByEmailRequest request,
      StreamObserver<GetReservationsByEmailResponse> responseObserver) {

    try {
      GetReservationsByEmailResponse.Builder result =
          GetReservationsByEmailResponse.newBuilder();

      for (ReservationEntity entity
          : reservationService.getReservationsForStudent(
              request.getStudentEmail())) {

        ReservationDetails details = ReservationDetails.newBuilder()
            .setReservation(toProto(entity))
            .setScreening(toProto(entity.getScreening()))
            .build();

        result.addReservations(details);
      }

      responseObserver.onNext(result.build());
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, invalidArgument(exception.getMessage()));

    } catch (Exception exception) {
      log.error("Loading student reservations failed", exception);
      fail(responseObserver, internal("The reservations could not be loaded"));
    }
  }

  @Override
  public void cancelReservation(
      CancelReservationRequest request,
      StreamObserver<CancelReservationResponse> responseObserver) {

    try {
      reservationService.cancelReservation(
          request.getReservationId(),
          request.getStudentEmail());

      CancelReservationResponse response =
          CancelReservationResponse.newBuilder()
              .setSuccess(true)
              .setMessage("Reservation cancelled successfully.")
              .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, invalidArgument(exception.getMessage()));

    } catch (ResourceNotFoundException exception) {
      fail(responseObserver, notFound(exception.getMessage()));

    } catch (DataAccessResourceFailureException exception) {
      log.error("Database unavailable during cancellation", exception);
      fail(responseObserver, Status.UNAVAILABLE.withDescription(
          "The reservation could not be cancelled. Please try again"));

    } catch (Exception exception) {
      log.error("Cancelling reservation {} failed",
          request.getReservationId(), exception);
      fail(responseObserver, internal("The reservation could not be cancelled"));
    }
  }
  /** Entity to protobuf mapping, the endpoint's own responsibility. */
  private static Screening toProto(ScreeningEntity entity) {
    Long movieId = entity.getMovieId();

    return Screening.newBuilder()
        .setId(entity.getId() == null ? 0L : entity.getId())
        .setMovieTitle(entity.getMovieTitle())
        .setStartTime(entity.getStartTime().toString())
        .setRoom(entity.getRoom())
        .setMovieId(movieId == null ? 0L : movieId)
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

  // --- Domain exception to gRPC status mapping ------------------------------

  private static void fail(StreamObserver<?> responseObserver, Status status) {
    responseObserver.onError(status.asRuntimeException());
  }

  private static Status invalidArgument(String description) {
    return Status.INVALID_ARGUMENT.withDescription(description);
  }

  private static Status notFound(String description) {
    return Status.NOT_FOUND.withDescription(description);
  }

  private static Status alreadyExists(String description) {
    return Status.ALREADY_EXISTS.withDescription(description);
  }

  private static Status failedPrecondition(String description) {
    return Status.FAILED_PRECONDITION.withDescription(description);
  }

  private static Status internal(String description) {
    return Status.INTERNAL.withDescription(description);
  }
}
