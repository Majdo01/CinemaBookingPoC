package dk.via.cinema.exception;

/**
 * The screening or reservation the request refers to does not exist.
 * The gRPC layer maps it to NOT_FOUND, which the C# API answers with
 * HTTP 404.
 */
public class ResourceNotFoundException extends RuntimeException {

  public ResourceNotFoundException(String message) {
    super(message);
  }
}
