package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.repository.ScreeningRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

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

  public ScreeningService(
      ScreeningRepository screeningRepository,
      MovieService movieService) {
    this.screeningRepository = screeningRepository;
    this.movieService = movieService;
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
   * @return the saved screening, with the id the database generated
   * @throws InvalidRequestException when the movie is not in the catalogue,
   *                                 another room was requested, or the start
   *                                 time is not an ISO-8601 local date-time
   */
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

    return screeningRepository.save(
        new ScreeningEntity(movie, startTime, AUDITORIUM_NAME));
  }
}
