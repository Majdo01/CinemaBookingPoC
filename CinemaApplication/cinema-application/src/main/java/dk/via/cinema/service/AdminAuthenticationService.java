package dk.via.cinema.service;

import dk.via.cinema.entity.AdminEntity;
import dk.via.cinema.exception.AuthenticationFailedException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.repository.AdminRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Administrator accounts and their credentials.
 *
 * <p>Passwords are only ever handled as BCrypt hashes: {@link #createAdministrator}
 * hashes what it is given, and {@link #authenticate} compares a submitted
 * password with the stored hash. No method returns or logs a password or a
 * hash, and an unknown email and a wrong password produce the same failure.</p>
 */
@Service
public class AdminAuthenticationService {

  private static final Logger log =
      LoggerFactory.getLogger(AdminAuthenticationService.class);

  /** The single message shown for every rejected sign-in attempt. */
  public static final String INVALID_CREDENTIALS_MESSAGE =
      "The email or the password is incorrect.";

  public static final String MISSING_CREDENTIALS_MESSAGE =
      "Email and password are required.";

  /** Matches the email rule the C# API and the student flows use. */
  private static final Pattern EMAIL_PATTERN =
      Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  private static final int MAX_EMAIL_LENGTH = 255;

  /** Shortest password accepted for a new account. */
  public static final int MIN_PASSWORD_LENGTH = 8;

  private final AdminRepository adminRepository;
  private final PasswordEncoder passwordEncoder;

  /**
   * A hash of a value nobody knows, compared when the email does not exist so
   * that an unknown address costs the same work as a known one.
   */
  private volatile String placeholderHash;

  public AdminAuthenticationService(
      AdminRepository adminRepository,
      PasswordEncoder passwordEncoder) {
    this.adminRepository = adminRepository;
    this.passwordEncoder = passwordEncoder;
  }

  /** The identity of an administrator whose credentials were accepted. */
  public record AuthenticatedAdmin(Long id, String email, String role) {

  }

  /**
   * Checks a submitted email and password against the stored account.
   *
   * @return the authenticated administrator
   * @throws InvalidRequestException      when a field is missing
   * @throws AuthenticationFailedException when the credentials do not match,
   *                                      with the same message for an unknown
   *                                      email and for a wrong password
   */
  @Transactional(readOnly = true)
  public AuthenticatedAdmin authenticate(String rawEmail, String rawPassword) {

    String email = normaliseEmail(rawEmail);

    if (email.isEmpty() || rawPassword == null || rawPassword.isBlank()) {
      throw new InvalidRequestException(MISSING_CREDENTIALS_MESSAGE);
    }

    Optional<AdminEntity> admin =
        adminRepository.findByEmailIgnoreCase(email);

    if (admin.isEmpty()) {
      // Same comparison as a real check, with a value that cannot match.
      passwordEncoder.matches(rawPassword, placeholderHash());
      throw new AuthenticationFailedException(INVALID_CREDENTIALS_MESSAGE);
    }

    String storedHash = admin.get().getPasswordHash();

    if (storedHash == null || !passwordEncoder.matches(rawPassword, storedHash)) {
      throw new AuthenticationFailedException(INVALID_CREDENTIALS_MESSAGE);
    }

    AdminEntity account = admin.get();

    if (!account.isAdmin()) {
      // An account that is not an administrator cannot sign in here; the
      // message is the same so the caller learns nothing about the account.
      log.warn("Account {} was rejected because it does not have the {} role",
          account.getId(), AdminEntity.ROLE_ADMIN);
      throw new AuthenticationFailedException(INVALID_CREDENTIALS_MESSAGE);
    }

    return new AuthenticatedAdmin(
        account.getId(), account.getEmail(), account.getRole());
  }

  /**
   * Creates an administrator account with a BCrypt hash of the given password.
   * Only the bootstrap runner calls this; there is no public registration.
   *
   * @throws InvalidRequestException when the email or the password is unusable
   *                                 or the address already has an account
   */
  @Transactional
  public AdminEntity createAdministrator(String rawEmail, String rawPassword) {

    String email = normaliseEmail(rawEmail);

    if (!isValidEmail(email)) {
      throw new InvalidRequestException("A valid administrator email is required.");
    }

    if (rawPassword == null || rawPassword.length() < MIN_PASSWORD_LENGTH) {
      throw new InvalidRequestException(
          "The administrator password must be at least "
              + MIN_PASSWORD_LENGTH + " characters.");
    }

    if (adminRepository.existsByEmailIgnoreCase(email)) {
      throw new InvalidRequestException(
          "An administrator with this email already exists.");
    }

    AdminEntity admin = adminRepository.save(
        new AdminEntity(
            email,
            passwordEncoder.encode(rawPassword),
            AdminEntity.ROLE_ADMIN));

    // The password itself is never logged.
    log.info("Administrator account {} was created.", admin.getId());

    return admin;
  }

  @Transactional(readOnly = true)
  public boolean administratorExists(String rawEmail) {
    String email = normaliseEmail(rawEmail);

    return !email.isEmpty() && adminRepository.existsByEmailIgnoreCase(email);
  }

  /** Trimmed and lower case: the stored form of every address. */
  public static String normaliseEmail(String rawEmail) {
    return rawEmail == null ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
  }

  private static boolean isValidEmail(String email) {
    return !email.isEmpty()
        && email.length() <= MAX_EMAIL_LENGTH
        && EMAIL_PATTERN.matcher(email).matches();
  }

  private String placeholderHash() {
    String hash = placeholderHash;

    if (hash == null) {
      // Built once, from a random value, so the comparison costs the same as a
      // real one but can never succeed.
      hash = passwordEncoder.encode(UUID.randomUUID().toString());
      placeholderHash = hash;
    }

    return hash;
  }
}
