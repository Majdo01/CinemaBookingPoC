package dk.via.cinema.exception;

/**
 * The request itself is unusable (missing field, wrong format, ...).
 * The gRPC layer maps it to INVALID_ARGUMENT, which the C# API answers
 * with HTTP 400.
 */
public class InvalidRequestException extends RuntimeException {

  public InvalidRequestException(String message) {
    super(message);
  }
}
