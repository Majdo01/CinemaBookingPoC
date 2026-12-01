package dk.via.cinema.service;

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

  static final String START_TIME_FORMAT_MESSAGE =
      "startTime must be a valid ISO-8601 local date-time, "
          + "for example 2026-12-05T21:00:00.";

  private final ScreeningRepository screeningRepository;

  public ScreeningService(ScreeningRepository screeningRepository) {
    this.screeningRepository = screeningRepository;
  }

  public List<ScreeningEntity> listScreenings() {
    return screeningRepository.findAll();
  }

  /**
   * Validates and persists a new screening.
   *
   * @return the saved screening, with the id the database generated
   * @throws InvalidRequestException when a field is empty or the start time
   *                                 is not an ISO-8601 local date-time
   */
  public ScreeningEntity createScreening(
      String rawMovieTitle,
      String rawStartTime,
      String rawRoom) {

    String movieTitle = rawMovieTitle.trim();
    String room = rawRoom.trim();
    String startTimeValue = rawStartTime.trim();

    if (movieTitle.isEmpty()) {
      throw new InvalidRequestException("movieTitle must not be empty.");
    }

    if (room.isEmpty()) {
      throw new InvalidRequestException("room must not be empty.");
    }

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
        new ScreeningEntity(movieTitle, startTime, room));
  }
}
