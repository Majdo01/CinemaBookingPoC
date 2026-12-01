package dk.via.cinema.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

  /**
   * The application stores screening start times as local date-times without a
   * zone ({@code screenings.start_time} is a TIMESTAMP and the entity uses
   * {@link java.time.LocalDateTime}). The system default zone is therefore the
   * clock the business rules must use: it keeps "now" and the stored start
   * times in the same frame of reference.
   *
   * <p>Exposing it as a bean lets tests replace it with a fixed clock instead
   * of waiting for real time to pass.</p>
   */
  @Bean
  public Clock clock() {
    return Clock.systemDefaultZone();
  }
}
