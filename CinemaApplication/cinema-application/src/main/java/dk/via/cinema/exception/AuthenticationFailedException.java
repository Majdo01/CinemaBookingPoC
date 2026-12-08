package dk.via.cinema.exception;

/**
 * The submitted credentials do not belong to an administrator account.
 *
 * <p>The message is deliberately the same whether the email is unknown or the
 * password is wrong, so a caller cannot learn which administrator addresses
 * exist. The gRPC layer maps it to UNAUTHENTICATED, which the C# API answers
 * with HTTP 401.</p>
 */
public class AuthenticationFailedException extends RuntimeException {

  public AuthenticationFailedException(String message) {
    super(message);
  }
}
