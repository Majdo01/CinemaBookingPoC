package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.repository.ScreeningRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import dk.via.cinema.repository.ReservationRepository;
import java.time.Clock;

import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.ResourceNotFoundException;
import org.springframework.transaction.annotation.Transactional;
import java.util.Objects;

import dk.via.cinema.repository.MovieVotingSessionRepository;
/**
 * Screening business logic: listing screenings and creating a new one.
 *
 * <p>Validation lives here, not in the gRPC endpoint, so that a caller other
 * than gRPC (a future REST controller, a background job) gets the same rules.
 * Repository failures are logged and rethrown unchanged; the gRPC layer turns
 * them into a generic INTERNAL error.</p>
 */
@Service
public class ScreeningService {

  /** The cinema has exactly one screening room. */
  public static final String AUDITORIUM_NAME = "Auditorium 2";

  static final String START_TIME_FORMAT_MESSAGE =
      "startTime must be a valid ISO-8601 local date-time, "
          + "for example 2026-12-05T21:00:00.";

  private final ScreeningRepository screeningRepository;
  private final MovieService movieService;
  private final ReservationRepository reservationRepository;
  private final Clock clock;
  private final MovieVotingSessionRepository movieVotingSessionRepository;
  private final ScreeningSlotLock screeningSlotLock;

  public ScreeningService(
      ScreeningRepository screeningRepository,
      MovieService movieService,
      ReservationRepository reservationRepository,
      Clock clock,
      MovieVotingSessionRepository movieVotingSessionRepository,
      ScreeningSlotLock screeningSlotLock) {

    this.screeningRepository = screeningRepository;
    this.movieService = movieService;
    this.reservationRepository = reservationRepository;
    this.clock = clock;
    this.movieVotingSessionRepository = movieVotingSessionRepository;
    this.screeningSlotLock = screeningSlotLock;
  }

  public List<ScreeningEntity> listScreenings() {
    return screeningRepository.findAll();
  }

  /**
   * Validates and persists a new screening.
   *
   * <p>The movie must come from the catalogue and the room is always
   * {@link #AUDITORIUM_NAME}: the cinema has no second room, so a request for
   * another room is rejected instead of silently ignored.</p>
   *
   * <p>The start time must be in the future and the slot must still be free.
   * These are the same rules {@link #updateScreening} applies, so a time that
   * cannot be booked by an update cannot be booked by a create either.</p>
   *
   * @return the saved screening, with the id the database generated
   * @throws InvalidRequestException when the movie is not in the catalogue,
   *                                 another room was requested, the start
   *                                 time is not an ISO-8601 local date-time,
   *                                 or the start time is not in the future
   * @throws ConflictException       when another screening already uses the
   *                                 same room and start time
   */
  @Transactional
  public ScreeningEntity createScreening(
      Long movieId,
      String rawStartTime,
      String rawRoom) {

    MovieEntity movie = movieService.requireMovie(movieId);

    String requestedRoom = rawRoom == null ? "" : rawRoom.trim();

    if (!requestedRoom.isEmpty()
        && !requestedRoom.equalsIgnoreCase(AUDITORIUM_NAME)) {
      throw new InvalidRequestException(
          "The cinema has only one screening room: " + AUDITORIUM_NAME + ".");
    }

    String startTimeValue = rawStartTime == null ? "" : rawStartTime.trim();

    if (startTimeValue.isEmpty()) {
      throw new InvalidRequestException(START_TIME_FORMAT_MESSAGE);
    }

    LocalDateTime startTime;

    try {
      // LocalDateTime.parse rejects a trailing offset or "Z", which is what
      // the project wants: the C# client sends a zone-less local date-time.
      startTime = LocalDateTime.parse(startTimeValue);
    } catch (DateTimeParseException exception) {
      throw new InvalidRequestException(START_TIME_FORMAT_MESSAGE);
    }

    if (!startTime.isAfter(LocalDateTime.now(clock))) {
      throw new InvalidRequestException(
          "Screening must be in the future.");
    }

    // The same lock is used when a voting session is published for a slot, so
    // a manual screening and an open voting session cannot both take it.
    screeningSlotLock.lock(startTime, AUDITORIUM_NAME);

    if (screeningRepository.existsByStartTimeAndRoom(
        startTime, AUDITORIUM_NAME)) {
      throw new ConflictException(
          "The selected time is already booked.");
    }

    if (movieVotingSessionRepository
        .existsByPlannedStartTimeAndRoomAndStatus(
            startTime, AUDITORIUM_NAME, "OPEN")) {
      throw new ConflictException(
          "An open voting session is planned for this screening slot.");
    }

    return screeningRepository.save(
        new ScreeningEntity(movie, startTime, AUDITORIUM_NAME));
  }

  @Transactional
  public ScreeningEntity updateScreening(
      Long screeningId,
      Long movieId,
      String rawStartTime) {

    if (screeningId == null || screeningId <= 0) {
      throw new InvalidRequestException("Invalid screening ID.");
    }

    ScreeningEntity screening = screeningRepository
        .findById(screeningId)
        .orElseThrow(() -> new ResourceNotFoundException(
            "Screening not found."));

    MovieEntity movie = movieService.requireMovie(movieId);

    LocalDateTime startTime;

    try {
      startTime = LocalDateTime.parse(
          rawStartTime == null ? "" : rawStartTime.trim());
    } catch (DateTimeParseException e) {
      throw new InvalidRequestException(START_TIME_FORMAT_MESSAGE);
    }

    LocalDateTime now = LocalDateTime.now(clock);

    if (!startTime.isAfter(now)
        || !screening.getStartTime().isAfter(now)) {
      throw new InvalidRequestException(
          "Screening must be in the future.");
    }

    if (!AUDITORIUM_NAME.equals(screening.getRoom())) {
      throw new InvalidRequestException("Invalid auditorium.");
    }

    if (Objects.equals(screening.getMovieId(), movieId)
        && screening.getStartTime().equals(startTime)) {
      return screening;
    }

    if (reservationRepository.existsByScreening_Id(screeningId)) {
      throw new ConflictException(
          "Screening has existing reservations.");
    }

    if (screeningRepository.existsByStartTimeAndRoomAndIdNot(
        startTime, AUDITORIUM_NAME, screeningId)) {
      throw new ConflictException(
          "The selected time is already booked.");
    }

    if (!screening.getStartTime().equals(startTime)) {
      movieVotingSessionRepository.findByScreening_Id(screeningId)
          .ifPresent(session ->
              session.updateVotingDeadline(startTime, now));
    }

    screening.updateDetails(movie, startTime);

    return screeningRepository.save(screening);
  }

  @Transactional
  public void cancelScreening(Long screeningId) {

    if (screeningId == null || screeningId <= 0) {
      throw new InvalidRequestException("Invalid screening ID.");
    }

    ScreeningEntity screening = screeningRepository
        .findById(screeningId)
        .orElseThrow(() -> new ResourceNotFoundException(
            "Screening not found."));

    if (!screening.getStartTime().isAfter(LocalDateTime.now(clock))) {
      throw new ConflictException(
          "A screening that has already started cannot be cancelled.");
    }

    if (reservationRepository.existsByScreening_Id(screeningId)) {
      throw new ConflictException(
          "Screening has existing reservations.");
    }

    // A screening that came from voting already has a CLOSED voting session;
    // cancelling it is allowed. Only an OPEN session blocks cancellation,
    // because students could still be voting for its slot.
    var votingSession = movieVotingSessionRepository
        .findByScreening_Id(screeningId);

    if (votingSession.isPresent()
        && !votingSession.get().isClosed()) {
      throw new ConflictException(
          "Screening has an open voting session.");
    }

    // Keep the voting session, its proposals, votes and winner. Only the link
    // to the cancelled screening is cleared; V12 also enforces this at the
    // database level with ON DELETE SET NULL.
    votingSession.ifPresent(session -> {
      session.unlinkScreening();
      movieVotingSessionRepository.save(session);
    });

    screeningRepository.delete(screening);
  }
}
