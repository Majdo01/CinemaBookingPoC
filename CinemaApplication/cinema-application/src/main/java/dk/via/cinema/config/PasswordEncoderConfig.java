package dk.via.cinema.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * BCrypt is used for administrator passwords: every hash contains its own salt
 * and a work factor, so the same password never produces the same hash twice
 * and comparing a password is deliberately slow.
 */
@Configuration
public class PasswordEncoderConfig {

  /** Default strength (10) of BCryptPasswordEncoder. */
  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }
}
