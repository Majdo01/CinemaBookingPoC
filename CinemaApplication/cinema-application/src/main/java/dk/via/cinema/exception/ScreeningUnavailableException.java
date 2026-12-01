package dk.via.cinema.exception;

/**
 * The screening exists but can no longer be reserved because its start date
 * and time is reached or in the past.
 *
 * <p>The gRPC layer maps it to FAILED_PRECONDITION: unlike NOT_FOUND the
 * screening is still there, the current state of the data simply does not
 * allow the operation. The C# API answers with HTTP 409.</p>
 */
public class ScreeningUnavailableException extends RuntimeException {

  public ScreeningUnavailableException(String message) {
    super(message);
  }
}
