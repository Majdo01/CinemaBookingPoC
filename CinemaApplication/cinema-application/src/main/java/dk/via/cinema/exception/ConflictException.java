package dk.via.cinema.exception;

/**
 * The request is valid but collides with an existing reservation (the seat is
 * taken, or the student already reserved this screening).
 * The gRPC layer maps it to ALREADY_EXISTS, which the C# API answers with
 * HTTP 409.
 */
public class ConflictException extends RuntimeException {

  public ConflictException(String message) {
    super(message);
  }
}
