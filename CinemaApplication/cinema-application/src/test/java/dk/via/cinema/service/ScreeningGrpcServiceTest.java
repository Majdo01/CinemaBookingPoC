package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.ReservationEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.grpc.CancelReservationRequest;
import dk.via.cinema.grpc.CancelReservationResponse;
import dk.via.cinema.grpc.CreateReservationRequest;
import dk.via.cinema.grpc.CreateReservationResponse;
import dk.via.cinema.grpc.CreateScreeningRequest;
import dk.via.cinema.grpc.CreateScreeningResponse;
import dk.via.cinema.grpc.EmptyRequest;
import dk.via.cinema.grpc.GetReservationsByEmailRequest;
import dk.via.cinema.grpc.GetReservationsByEmailResponse;
import dk.via.cinema.grpc.ReservedSeatsRequest;
import dk.via.cinema.grpc.ReservedSeatsResponse;
import dk.via.cinema.grpc.ScreeningList;
import dk.via.cinema.repository.ReservationRepository;
import dk.via.cinema.repository.ScreeningRepository;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import dk.via.cinema.repository.MovieVotingSessionRepository;

@ExtendWith(MockitoExtension.class)
class ScreeningGrpcServiceTest {

  @Mock
  private ScreeningRepository screeningRepository;

  @Mock
  private ReservationRepository reservationRepository;

  @Mock
  private MovieVotingSessionRepository movieVotingSessionRepository;

  @Mock
  private MovieService movieService;

  @Mock
  private ScreeningSlotLock screeningSlotLock;

  private ScreeningGrpcService screeningGrpcService;

  @BeforeEach
  void setUp() {
    // The endpoint delegates to the two business services, so wiring the real
    // ones keeps these tests covering the whole path from request to response.
    // A fixed clock makes the start-time rule deterministic.
    Clock clock = Clock.fixed(
        LocalDateTime.of(2026, 1, 1, 10, 0).toInstant(ZoneOffset.UTC),
        ZoneOffset.UTC);

    screeningGrpcService = new ScreeningGrpcService(
        new ScreeningService(
            screeningRepository, movieService, reservationRepository,
            clock, movieVotingSessionRepository, screeningSlotLock),
        new ReservationService(
            screeningRepository, reservationRepository, clock));
  }

  @Test
  void createScreeningPersistsTheCatalogueMovieAndAuditorium2() {
    when(movieService.requireMovie(1L))
        .thenReturn(movie(1L, "Dune: Part Two"));
    when(screeningRepository.save(any(ScreeningEntity.class)))
        .thenAnswer(invocation -> {
          ScreeningEntity entity = invocation.getArgument(0);
          ReflectionTestUtils.setField(entity, "id", 42L);
          return entity;
        });

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(1L, "2026-12-05T21:00:00", "Auditorium 2"),
        observer);

    assertNull(observer.error, "successful creation must not report an error");
    assertTrue(observer.completed, "the response must be completed");
    assertEquals(1, observer.values.size());

    CreateScreeningResponse response = observer.values.get(0);
    assertTrue(response.getSuccess());
    assertEquals("Screening created successfully.", response.getMessage());
    assertEquals(42L, response.getScreening().getId());
    assertEquals(1L, response.getScreening().getMovieId());
    assertEquals("Dune: Part Two", response.getScreening().getMovieTitle());
    assertEquals("2026-12-05T21:00", response.getScreening().getStartTime());
    assertEquals("Auditorium 2", response.getScreening().getRoom());

    ArgumentCaptor<ScreeningEntity> captor =
        ArgumentCaptor.forClass(ScreeningEntity.class);
    verify(screeningRepository).save(captor.capture());

    ScreeningEntity saved = captor.getValue();
    assertEquals(1L, saved.getMovieId());
    assertEquals("Dune: Part Two", saved.getMovieTitle());
    assertEquals(LocalDateTime.of(2026, 12, 5, 21, 0), saved.getStartTime());
    assertEquals("Auditorium 2", saved.getRoom());
  }

  @Test
  void createScreeningDefaultsABlankRoomToAuditorium2() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));
    when(screeningRepository.save(any(ScreeningEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, " 2026-12-05T21:00:00 ", "   "),
        observer);

    ArgumentCaptor<ScreeningEntity> captor =
        ArgumentCaptor.forClass(ScreeningEntity.class);
    verify(screeningRepository).save(captor.capture());

    assertEquals("Perfect Days", captor.getValue().getMovieTitle());
    assertEquals("Auditorium 2", captor.getValue().getRoom());
  }

  @Test
  void createScreeningAcceptsTheAuditoriumNameInAnyCase() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));
    when(screeningRepository.save(any(ScreeningEntity.class)))
        .thenAnswer(invocation -> {
          ScreeningEntity entity = invocation.getArgument(0);
          ReflectionTestUtils.setField(entity, "id", 7L);
          return entity;
        });

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "2026-12-05T21:00:00", "  auditorium 2 "),
        observer);

    ArgumentCaptor<ScreeningEntity> captor =
        ArgumentCaptor.forClass(ScreeningEntity.class);
    verify(screeningRepository).save(captor.capture());

    assertEquals("Perfect Days", captor.getValue().getMovieTitle());
    assertEquals("Auditorium 2", captor.getValue().getRoom());
  }

  @Test
  void createScreeningWithMalformedStartTimeReportsInvalidArgument() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "tomorrow evening", "Auditorium 2"),
        observer);

    assertTrue(observer.values.isEmpty(), "a rejected request must not produce a response");
    assertFalse(observer.completed);
    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("startTime"));

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningWithoutACatalogueMovieReportsInvalidArgument() {
    when(movieService.requireMovie(0L)).thenThrow(new InvalidRequestException(
        "A movie from the catalogue must be selected."));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(0L, "2026-12-05T21:00:00", "Auditorium 2"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription()
        .contains("catalogue"));

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningWithAnUnknownMovieReportsInvalidArgument() {
    when(movieService.requireMovie(99L)).thenThrow(new InvalidRequestException(
        "Movie with id 99 does not exist in the catalogue."));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(99L, "2026-12-05T21:00:00", "Auditorium 2"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("99"));

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningInAnotherRoomReportsInvalidArgument() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "2026-12-05T21:00:00", "Sal 1"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("room"));
    assertTrue(observer.status().getStatus().getDescription()
        .contains("Auditorium 2"));

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningWithEmptyStartTimeReportsInvalidArgument() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "", "Auditorium 2"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningWithStartTimeWithOffsetReportsInvalidArgument() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "2026-12-05T21:00:00Z", "Auditorium 2"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningWithAPastStartTimeReportsInvalidArgument() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    // The fixed clock reads 2026-01-01T10:00, so this start time has passed.
    screeningGrpcService.createScreening(
        request(4L, "2025-12-31T21:00:00", "Auditorium 2"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());
    assertEquals("Screening must be in the future.",
        observer.status().getStatus().getDescription());

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningAtTheCurrentTimeReportsInvalidArgument() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "2026-01-01T10:00:00", "Auditorium 2"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());
    assertEquals("Screening must be in the future.",
        observer.status().getStatus().getDescription());

    verifyNoInteractions(screeningRepository);
  }

  @Test
  void createScreeningForATakenSlotReportsFailedPreconditionAndSavesNothing() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));
    when(screeningRepository.existsByStartTimeAndRoom(
        LocalDateTime.of(2026, 12, 5, 21, 0), "Auditorium 2"))
        .thenReturn(true);

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "2026-12-05T21:00:00", "Auditorium 2"),
        observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.FAILED_PRECONDITION,
        error.getStatus().getCode());
    assertEquals("The selected time is already booked.",
        error.getStatus().getDescription());

    assertTrue(observer.values.isEmpty(),
        "a rejected request must not produce a response");
    assertFalse(observer.completed);
    verify(screeningRepository, never()).save(any(ScreeningEntity.class));
  }

  @Test
  void createScreeningChecksTheSlotInTheOnlyAuditorium() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));
    when(screeningRepository.save(any(ScreeningEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "2026-12-05T21:00:00", "auditorium 2"),
        observer);

    assertNull(observer.error);
    verify(screeningRepository).existsByStartTimeAndRoom(
        LocalDateTime.of(2026, 12, 5, 21, 0), "Auditorium 2");
  }

  @Test
  void createScreeningReportsInternalErrorWhenRepositoryFails() {
    when(movieService.requireMovie(4L))
        .thenReturn(movie(4L, "Perfect Days"));
    when(screeningRepository.save(any(ScreeningEntity.class)))
        .thenThrow(new DataAccessResourceFailureException(
            "connection refused by database server"));

    CapturingObserver<CreateScreeningResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createScreening(
        request(4L, "2026-12-05T21:00:00", "Auditorium 2"),
        observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
    assertEquals("The screening could not be saved.", error.getStatus().getDescription());

    // Internal details must never reach the client.
    assertFalse(error.getStatus().getDescription()
        .contains("connection refused"));
    assertFalse(observer.completed);
  }

  @Test
  void listScreeningsReturnsAllPersistedScreenings() {
    ScreeningEntity first = entity(1L, "Dune: Part Two",
        LocalDateTime.of(2026, 1, 10, 18, 0), "Sal 1");
    ScreeningEntity second = entity(2L, "Oppenheimer",
        LocalDateTime.of(2026, 1, 10, 21, 0), "Sal 3");

    when(screeningRepository.findAll()).thenReturn(List.of(first, second));

    CapturingObserver<ScreeningList> observer = new CapturingObserver<>();

    screeningGrpcService.listScreenings(EmptyRequest.getDefaultInstance(), observer);

    assertNull(observer.error);
    assertTrue(observer.completed);
    assertEquals(1, observer.values.size());

    ScreeningList list = observer.values.get(0);
    assertEquals(2, list.getScreeningsCount());
    assertEquals("Dune: Part Two", list.getScreenings(0).getMovieTitle());
    assertEquals("2026-01-10T18:00", list.getScreenings(0).getStartTime());
    assertEquals("Sal 3", list.getScreenings(1).getRoom());
  }

  @Test
  void listScreeningsReportsInternalErrorWhenRepositoryFails() {
    when(screeningRepository.findAll())
        .thenThrow(new DataAccessResourceFailureException("database offline"));

    CapturingObserver<ScreeningList> observer = new CapturingObserver<>();

    screeningGrpcService.listScreenings(EmptyRequest.getDefaultInstance(), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
    assertFalse(error.getStatus().getDescription().contains("database offline"));
    assertFalse(observer.completed);
  }

  @Test
  void createReservationPersistsReservationForTheRequestedScreening() {
    ScreeningEntity screening = screening(10L);

    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(false);
    when(reservationRepository.existsByScreening_IdAndStudentEmail(10L, "ada@via.dk"))
        .thenReturn(false);
    when(reservationRepository.save(any(ReservationEntity.class)))
        .thenAnswer(invocation -> {
          ReservationEntity entity = invocation.getArgument(0);
          ReflectionTestUtils.setField(entity, "id", 77L);
          return entity;
        });

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5"), observer);

    assertNull(observer.error, "successful creation must not report an error");
    assertTrue(observer.completed, "the response must be completed");
    assertEquals(1, observer.values.size());

    CreateReservationResponse response = observer.values.get(0);
    assertTrue(response.getSuccess());
    assertEquals("Reservation created successfully.", response.getMessage());
    assertEquals(77L, response.getReservation().getId());
    assertEquals(10L, response.getReservation().getScreeningId());
    assertEquals("A5", response.getReservation().getSeatNumber());
    assertEquals("Ada", response.getReservation().getFirstName());
    assertEquals("Lovelace", response.getReservation().getLastName());
    assertEquals("ada@via.dk", response.getReservation().getStudentEmail());

    ArgumentCaptor<ReservationEntity> captor =
        ArgumentCaptor.forClass(ReservationEntity.class);
    verify(reservationRepository).save(captor.capture());

    ReservationEntity saved = captor.getValue();
    assertNotNull(saved.getScreening());
    assertEquals(10L, saved.getScreening().getId(),
        "the reservation must belong to the requested screening");
    assertEquals("A5", saved.getSeatNumber());
    assertEquals("Ada", saved.getFirstName());
    assertEquals("Lovelace", saved.getLastName());
    assertEquals("ada@via.dk", saved.getStudentEmail());
  }

  @Test
  void createReservationTrimsAndUpperCasesTheSeatNumber() {
    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening(10L)));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(false);
    when(reservationRepository.existsByScreening_IdAndStudentEmail(10L, "ada@via.dk"))
        .thenReturn(false);
    when(reservationRepository.save(any(ReservationEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "  a5 "), observer);

    assertNull(observer.error);

    ArgumentCaptor<ReservationEntity> captor =
        ArgumentCaptor.forClass(ReservationEntity.class);
    verify(reservationRepository).save(captor.capture());

    assertEquals("A5", captor.getValue().getSeatNumber());
  }

  @Test
  void createReservationForAnOccupiedSeatReportsAlreadyExists() {
    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening(10L)));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(true);

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5"), observer);

    assertTrue(observer.values.isEmpty(), "a rejected request must not produce a response");
    assertFalse(observer.completed);
    assertEquals(Status.Code.ALREADY_EXISTS, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("A5"));

    verify(reservationRepository, never()).save(any(ReservationEntity.class));
  }

  @Test
  void createReservationForAnUnknownScreeningReportsNotFound() {
    when(screeningRepository.findById(99L)).thenReturn(Optional.empty());

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(99L, "A5"), observer);

    assertEquals(Status.Code.NOT_FOUND, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("99"));

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void createReservationReportsAlreadyExistsWhenTheUniqueConstraintRejectsTheInsert() {
    // Simulates a simultaneous request that reserved the seat between this
    // request's pre-check and its insert.
    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening(10L)));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(false, true);
    when(reservationRepository.existsByScreening_IdAndStudentEmail(10L, "ada@via.dk"))
        .thenReturn(false);
    when(reservationRepository.save(any(ReservationEntity.class)))
        .thenThrow(new DataIntegrityViolationException(
            "duplicate key value violates unique constraint "
                + "\"uq_reservations_screening_seat\""));

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5"), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.ALREADY_EXISTS, error.getStatus().getCode());
    assertTrue(error.getStatus().getDescription().contains("A5"));

    // Database details must never reach the client.
    assertFalse(error.getStatus().getDescription().contains("duplicate key"));
    assertFalse(observer.completed);
  }

  @Test
  void createReservationWithEmptySeatNumberReportsInvalidArgument() {
    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "   "), observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("seatNumber"));

    verifyNoInteractions(screeningRepository, reservationRepository);
  }

  @Test
  void createReservationWithMissingScreeningIdReportsInvalidArgument() {
    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(0L, "A5"), observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("screeningId"));

    verifyNoInteractions(screeningRepository, reservationRepository);
  }

  @Test
  void createReservationReportsInternalErrorWhenRepositoryFails() {
    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening(10L)));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(false);
    when(reservationRepository.existsByScreening_IdAndStudentEmail(10L, "ada@via.dk"))
        .thenReturn(false);
    when(reservationRepository.save(any(ReservationEntity.class)))
        .thenThrow(new DataAccessResourceFailureException(
            "connection refused by database server"));

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5"), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
    assertEquals("The reservation could not be saved.",
        error.getStatus().getDescription());
    assertFalse(error.getStatus().getDescription().contains("connection refused"));
    assertFalse(observer.completed);
  }

  @Test
  void getReservedSeatsReturnsTheReservationsOfTheScreening() {
    ScreeningEntity screening = screening(10L);

    when(screeningRepository.existsById(10L)).thenReturn(true);
    when(reservationRepository.findByScreening_IdOrderByIdAsc(10L))
        .thenReturn(List.of(
            reservation(5L, screening, "A1"),
            reservation(6L, screening, "B2")));

    CapturingObserver<ReservedSeatsResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservedSeats(
        ReservedSeatsRequest.newBuilder().setScreeningId(10L).build(),
        observer);

    assertNull(observer.error);
    assertTrue(observer.completed);
    assertEquals(1, observer.values.size());

    ReservedSeatsResponse response = observer.values.get(0);
    assertEquals(2, response.getReservationsCount());
    assertEquals(5L, response.getReservations(0).getId());
    assertEquals(10L, response.getReservations(0).getScreeningId());
    assertEquals("A1", response.getReservations(0).getSeatNumber());
    assertEquals("Ada", response.getReservations(0).getFirstName());
    assertEquals("Lovelace", response.getReservations(0).getLastName());
    assertEquals("ada@via.dk", response.getReservations(0).getStudentEmail());
    assertEquals("B2", response.getReservations(1).getSeatNumber());
  }

  @Test
  void getReservedSeatsForAnUnknownScreeningReportsNotFound() {
    when(screeningRepository.existsById(99L)).thenReturn(false);

    CapturingObserver<ReservedSeatsResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservedSeats(
        ReservedSeatsRequest.newBuilder().setScreeningId(99L).build(),
        observer);

    assertEquals(Status.Code.NOT_FOUND, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("99"));

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void getReservedSeatsWithMissingScreeningIdReportsInvalidArgument() {
    CapturingObserver<ReservedSeatsResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservedSeats(
        ReservedSeatsRequest.newBuilder().setScreeningId(0L).build(),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());

    verifyNoInteractions(screeningRepository, reservationRepository);
  }

  @Test
  void getReservedSeatsReportsInternalErrorWhenRepositoryFails() {
    when(screeningRepository.existsById(10L)).thenReturn(true);
    when(reservationRepository.findByScreening_IdOrderByIdAsc(10L))
        .thenThrow(new DataAccessResourceFailureException("database offline"));

    CapturingObserver<ReservedSeatsResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservedSeats(
        ReservedSeatsRequest.newBuilder().setScreeningId(10L).build(),
        observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
    assertEquals("The reserved seats could not be loaded.",
        error.getStatus().getDescription());
    assertFalse(error.getStatus().getDescription().contains("database offline"));
    assertFalse(observer.completed);
  }

  @Test
  void createReservationNormalisesTheStudentEmailBeforeStoringIt() {
    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening(10L)));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(false);
    when(reservationRepository.existsByScreening_IdAndStudentEmail(10L, "ada@via.dk"))
        .thenReturn(false);
    when(reservationRepository.save(any(ReservationEntity.class)))
        .thenAnswer(invocation -> {
          ReservationEntity entity = invocation.getArgument(0);
          ReflectionTestUtils.setField(entity, "id", 91L);
          return entity;
        });

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "a5", "Ada", "Lovelace", "  Ada@VIA.dk "),
        observer);

    assertNull(observer.error);
    assertEquals("ada@via.dk",
        observer.values.get(0).getReservation().getStudentEmail());

    ArgumentCaptor<ReservationEntity> captor =
        ArgumentCaptor.forClass(ReservationEntity.class);
    verify(reservationRepository).save(captor.capture());

    // Trimming and lower-casing is what makes the duplicate check
    // case-insensitive; the stored value must be the normalised one.
    assertEquals("ada@via.dk", captor.getValue().getStudentEmail());
    verify(reservationRepository)
        .existsByScreening_IdAndStudentEmail(10L, "ada@via.dk");
  }

  @Test
  void createReservationForAStudentWhoAlreadyReservedTheScreeningReportsAlreadyExists() {
    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening(10L)));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "B2"))
        .thenReturn(false);
    when(reservationRepository.existsByScreening_IdAndStudentEmail(10L, "ada@via.dk"))
        .thenReturn(true);

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "B2"), observer);

    assertTrue(observer.values.isEmpty());
    assertFalse(observer.completed);
    assertEquals(Status.Code.ALREADY_EXISTS, observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription().contains("ada@via.dk"));

    verify(reservationRepository, never()).save(any(ReservationEntity.class));
  }

  @Test
  void createReservationReportsAlreadyExistsWhenTheStudentEmailConstraintRejectsTheInsert() {
    when(screeningRepository.findById(10L)).thenReturn(Optional.of(screening(10L)));
    when(reservationRepository.existsByScreening_IdAndSeatNumber(10L, "A5"))
        .thenReturn(false);
    when(reservationRepository.existsByScreening_IdAndStudentEmail(10L, "ada@via.dk"))
        .thenReturn(false, true);
    when(reservationRepository.save(any(ReservationEntity.class)))
        .thenThrow(new DataIntegrityViolationException(
            "duplicate key value violates unique constraint "
                + "\"uq_reservations_screening_student_email\""));

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5"), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.ALREADY_EXISTS, error.getStatus().getCode());
    assertTrue(error.getStatus().getDescription().contains("ada@via.dk"));
    assertFalse(error.getStatus().getDescription().contains("duplicate key"));
    assertFalse(observer.completed);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "",
      "   ",
      "ada",
      "ada@",
      "@via.dk",
      "ada@via",
      "ada via.dk",
      "ada@@via.dk"
  })
  void createReservationWithAnInvalidStudentEmailReportsInvalidArgument(
      String studentEmail) {
    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5", "Ada", "Lovelace", studentEmail),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription()
        .contains("studentEmail"));

    verifyNoInteractions(screeningRepository, reservationRepository);
  }

  @Test
  void createReservationWithEmptyFirstNameReportsInvalidArgument() {
    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5", "   ", "Lovelace", "ada@via.dk"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription()
        .contains("firstName"));

    verifyNoInteractions(screeningRepository, reservationRepository);
  }

  @Test
  void createReservationWithEmptyLastNameReportsInvalidArgument() {
    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5", "Ada", "  ", "ada@via.dk"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription()
        .contains("lastName"));

    verifyNoInteractions(screeningRepository, reservationRepository);
  }

  @Test
  void createReservationWithAnOverlongFirstNameReportsInvalidArgument() {
    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5", "A".repeat(256), "Lovelace", "ada@via.dk"),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription()
        .contains("firstName"));

    verifyNoInteractions(screeningRepository, reservationRepository);
  }

  @Test
  void createReservationForAScreeningThatAlreadyStartedReportsFailedPrecondition() {
    // The fixed clock in setUp() reads 2026-01-01T10:00, so this screening
    // started the evening before.
    ScreeningEntity started = entity(10L, "Dune: Part Two",
        LocalDateTime.of(2025, 12, 31, 20, 0), "Sal 2");

    when(screeningRepository.findById(10L)).thenReturn(Optional.of(started));

    CapturingObserver<CreateReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.createReservation(
        reservationRequest(10L, "A5"), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.FAILED_PRECONDITION,
        error.getStatus().getCode());
    assertEquals(ReservationService.SCREENING_STARTED_MESSAGE,
        error.getStatus().getDescription());

    assertTrue(observer.values.isEmpty(),
        "a rejected request must not produce a response");
    assertFalse(observer.completed);

    // Neither the duplicate checks nor the insert may be reached.
    verifyNoInteractions(reservationRepository);
  }

  @Test
  void getReservationsByEmailReturnsTheReservationAndItsScreening() {
    ScreeningEntity screening = entity(10L, "Dune: Part Two",
        LocalDateTime.of(2026, 12, 5, 21, 0), "Sal 2");

    when(reservationRepository.findByStudentEmailOrderByIdAsc("ada@via.dk"))
        .thenReturn(List.of(reservation(5L, screening, "A5")));

    CapturingObserver<GetReservationsByEmailResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservationsByEmail(
        GetReservationsByEmailRequest.newBuilder()
            .setStudentEmail("  Ada@VIA.dk ")
            .build(),
        observer);

    assertNull(observer.error);
    assertTrue(observer.completed);
    assertEquals(1, observer.values.size());

    GetReservationsByEmailResponse response = observer.values.get(0);
    assertEquals(1, response.getReservationsCount());

    assertEquals(5L, response.getReservations(0).getReservation().getId());
    assertEquals("A5", response.getReservations(0).getReservation().getSeatNumber());
    assertEquals("ada@via.dk",
        response.getReservations(0).getReservation().getStudentEmail());

    assertEquals("Dune: Part Two",
        response.getReservations(0).getScreening().getMovieTitle());
    assertEquals("2026-12-05T21:00",
        response.getReservations(0).getScreening().getStartTime());
    assertEquals("Sal 2", response.getReservations(0).getScreening().getRoom());

    // The address is normalised before it reaches the repository, so a student
    // finds reservations typed with different casing.
    verify(reservationRepository)
        .findByStudentEmailOrderByIdAsc("ada@via.dk");
  }

  @Test
  void getReservationsByEmailReturnsAnEmptyListForAStudentWithoutReservations() {
    when(reservationRepository.findByStudentEmailOrderByIdAsc("grace@via.dk"))
        .thenReturn(List.of());

    CapturingObserver<GetReservationsByEmailResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservationsByEmail(
        GetReservationsByEmailRequest.newBuilder()
            .setStudentEmail("grace@via.dk")
            .build(),
        observer);

    assertNull(observer.error);
    assertTrue(observer.completed);
    assertEquals(0, observer.values.get(0).getReservationsCount());
  }

  @Test
  void getReservationsByEmailWithAnInvalidEmailReportsInvalidArgument() {
    CapturingObserver<GetReservationsByEmailResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservationsByEmail(
        GetReservationsByEmailRequest.newBuilder()
            .setStudentEmail("ada@via")
            .build(),
        observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());
    assertTrue(observer.status().getStatus().getDescription()
        .contains("Student email"));

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void getReservationsByEmailReportsInternalErrorWhenRepositoryFails() {
    when(reservationRepository.findByStudentEmailOrderByIdAsc("ada@via.dk"))
        .thenThrow(new DataAccessResourceFailureException(
            "connection refused by database server"));

    CapturingObserver<GetReservationsByEmailResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.getReservationsByEmail(
        GetReservationsByEmailRequest.newBuilder()
            .setStudentEmail("ada@via.dk")
            .build(),
        observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
    assertFalse(error.getStatus().getDescription().contains("connection refused"));
    assertFalse(observer.completed);
  }

  @Test
  void cancelReservationDeletesTheReservationAndReportsSuccess() {
    when(reservationRepository.removeByIdAndStudentEmail(5L, "ada@via.dk"))
        .thenReturn(1);

    CapturingObserver<CancelReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.cancelReservation(
        cancelRequest(5L, "  Ada@VIA.dk "), observer);

    assertNull(observer.error, "a successful cancellation must not report an error");
    assertTrue(observer.completed);
    assertEquals(1, observer.values.size());

    CancelReservationResponse response = observer.values.get(0);
    assertTrue(response.getSuccess());
    assertEquals("Reservation cancelled successfully.", response.getMessage());

    verify(reservationRepository)
        .removeByIdAndStudentEmail(5L, "ada@via.dk");
  }

  @Test
  void cancelReservationForAReservationThatDoesNotExistReportsNotFound() {
    when(reservationRepository.removeByIdAndStudentEmail(99L, "ada@via.dk"))
        .thenReturn(0);

    CapturingObserver<CancelReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.cancelReservation(
        cancelRequest(99L, "ada@via.dk"), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.NOT_FOUND, error.getStatus().getCode());
    assertEquals(ReservationService.RESERVATION_NOT_FOUND_MESSAGE,
        error.getStatus().getDescription());

    assertTrue(observer.values.isEmpty());
    assertFalse(observer.completed);
  }

  @Test
  void cancelReservationOfAnotherStudentReportsNotFoundAndDeletesNothing() {
    // Reservation 5 belongs to Ada; Grace may not cancel it.
    when(reservationRepository.removeByIdAndStudentEmail(5L, "grace@via.dk"))
        .thenReturn(0);

    CapturingObserver<CancelReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.cancelReservation(
        cancelRequest(5L, "grace@via.dk"), observer);

    assertEquals(Status.Code.NOT_FOUND,
        observer.status().getStatus().getCode());

    // The delete is scoped to Grace's address, so Ada's row is untouched.
    verify(reservationRepository)
        .removeByIdAndStudentEmail(5L, "grace@via.dk");
    verify(reservationRepository, never())
        .removeByIdAndStudentEmail(5L, "ada@via.dk");
  }

  @Test
  void cancelReservationWithAnInvalidReservationIdReportsInvalidArgument() {
    CapturingObserver<CancelReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.cancelReservation(
        cancelRequest(0L, "ada@via.dk"), observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void cancelReservationWithAnInvalidEmailReportsInvalidArgument() {
    CapturingObserver<CancelReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.cancelReservation(
        cancelRequest(5L, "ada@via"), observer);

    assertEquals(Status.Code.INVALID_ARGUMENT,
        observer.status().getStatus().getCode());

    verifyNoInteractions(reservationRepository);
  }

  @Test
  void cancelReservationReportsUnavailableWhenTheDatabaseIsDown() {
    when(reservationRepository.removeByIdAndStudentEmail(5L, "ada@via.dk"))
        .thenThrow(new DataAccessResourceFailureException(
            "connection refused by database server"));

    CapturingObserver<CancelReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.cancelReservation(
        cancelRequest(5L, "ada@via.dk"), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.UNAVAILABLE, error.getStatus().getCode());
    assertFalse(error.getStatus().getDescription().contains("connection refused"));
  }

  @Test
  void cancelReservationReportsInternalErrorForAnUnexpectedFailure() {
    when(reservationRepository.removeByIdAndStudentEmail(5L, "ada@via.dk"))
        .thenThrow(new IllegalStateException("unexpected failure"));

    CapturingObserver<CancelReservationResponse> observer =
        new CapturingObserver<>();

    screeningGrpcService.cancelReservation(
        cancelRequest(5L, "ada@via.dk"), observer);

    StatusRuntimeException error = observer.status();
    assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
    assertEquals("The reservation could not be cancelled",
        error.getStatus().getDescription());
    assertFalse(error.getStatus().getDescription().contains("unexpected failure"));
  }

  private static CancelReservationRequest cancelRequest(
      long reservationId,
      String studentEmail) {
    return CancelReservationRequest.newBuilder()
        .setReservationId(reservationId)
        .setStudentEmail(studentEmail)
        .build();
  }

  private static CreateReservationRequest reservationRequest(
      long screeningId,
      String seatNumber) {
    return reservationRequest(
        screeningId, seatNumber, "Ada", "Lovelace", "ada@via.dk");
  }

  private static CreateReservationRequest reservationRequest(
      long screeningId,
      String seatNumber,
      String firstName,
      String lastName,
      String studentEmail) {
    return CreateReservationRequest.newBuilder()
        .setScreeningId(screeningId)
        .setSeatNumber(seatNumber)
        .setFirstName(firstName)
        .setLastName(lastName)
        .setStudentEmail(studentEmail)
        .build();
  }

  private static ScreeningEntity screening(long id) {
    return entity(id, "Dune: Part Two",
        LocalDateTime.of(2026, 12, 5, 21, 0), "Sal 2");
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

  private static CreateScreeningRequest request(
      long movieId,
      String startTime,
      String room) {
    return CreateScreeningRequest.newBuilder()
        .setMovieId(movieId)
        .setStartTime(startTime)
        .setRoom(room)
        .build();
  }

  private static MovieEntity movie(long id, String title) {
    MovieEntity movie = new MovieEntity(title);
    ReflectionTestUtils.setField(movie, "id", id);
    return movie;
  }

  private static ScreeningEntity entity(
      long id,
      String movieTitle,
      LocalDateTime startTime,
      String room) {
    ScreeningEntity entity = new ScreeningEntity(movieTitle, startTime, room);
    ReflectionTestUtils.setField(entity, "id", id);
    return entity;
  }

  /** Minimal observer that records what the service publishes. */
  private static final class CapturingObserver<T>
      implements StreamObserver<T> {

    private final List<T> values = new ArrayList<>();
    private Throwable error;
    private boolean completed;

    @Override
    public void onNext(T value) {
      values.add(value);
    }

    @Override
    public void onError(Throwable throwable) {
      this.error = throwable;
    }

    @Override
    public void onCompleted() {
      this.completed = true;
    }

    private StatusRuntimeException status() {
      assertNotNull(error, "expected the call to fail");
      assertTrue(error instanceof StatusRuntimeException,
          "expected a StatusRuntimeException");
      return (StatusRuntimeException) error;
    }
  }
}
