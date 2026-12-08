package dk.via.cinema.config;

import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.service.AdminAuthenticationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator account from configuration at startup.
 *
 * <p>There is no public administrator registration, so the first account is
 * created here instead. The credentials come from the environment
 * ({@code ADMIN_BOOTSTRAP_EMAIL} and {@code ADMIN_BOOTSTRAP_PASSWORD}, mapped
 * to {@code cinema.admin.bootstrap.*} in application.properties), never from
 * code: a checkout without those variables simply has no administrator and
 * says so in the log. The password is hashed before it is stored and is never
 * logged.</p>
 *
 * <p>When an account with the configured email already exists nothing is
 * changed, so restarting the application does not overwrite a rotated
 * password.</p>
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

  private final AdminAuthenticationService adminAuthenticationService;
  private final String email;
  private final String password;

  public AdminBootstrap(
      AdminAuthenticationService adminAuthenticationService,
      @Value("${cinema.admin.bootstrap.email:}") String email,
      @Value("${cinema.admin.bootstrap.password:}") String password) {
    this.adminAuthenticationService = adminAuthenticationService;
    this.email = email;
    this.password = password;
  }

  @Override
  public void run(ApplicationArguments args) {

    boolean hasEmail = email != null && !email.isBlank();
    boolean hasPassword = password != null && !password.isBlank();

    if (!hasEmail && !hasPassword) {
      log.info("No bootstrap administrator is configured "
          + "(ADMIN_BOOTSTRAP_EMAIL / ADMIN_BOOTSTRAP_PASSWORD), so no "
          + "administrator account was created.");
      return;
    }

    if (!hasEmail || !hasPassword) {
      log.warn("Both ADMIN_BOOTSTRAP_EMAIL and ADMIN_BOOTSTRAP_PASSWORD must be "
          + "set to create the first administrator; no account was created.");
      return;
    }

    try {
      if (adminAuthenticationService.administratorExists(email)) {
        log.info("The administrator account for {} already exists.",
            AdminAuthenticationService.normaliseEmail(email));
        return;
      }

      adminAuthenticationService.createAdministrator(email, password);

      log.info("The first administrator account for {} was created from the "
              + "bootstrap configuration.",
          AdminAuthenticationService.normaliseEmail(email));

    } catch (InvalidRequestException exception) {
      // e.g. a password shorter than the minimum. Never log the password.
      log.error("The bootstrap administrator was not created: {}",
          exception.getMessage());
    }
  }
}
