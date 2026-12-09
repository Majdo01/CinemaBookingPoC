package dk.via.cinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "movie_voting_sessions")
public class MovieVotingSessionEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @OneToOne
  @JoinColumn(name = "screening_id", nullable = false, unique = true)
  private ScreeningEntity screening;

  @Column(name = "status", nullable = false)
  private String status;

  @Column(name = "voting_deadline", nullable = false)
  private LocalDateTime votingDeadline;

  public MovieVotingSessionEntity(ScreeningEntity screening) {
    this.screening = screening;
    this.status = "OPEN";
    this.votingDeadline = screening.getStartTime().minusHours(24);
  }

  public MovieVotingSessionEntity() {
  }

  public Long getId() {
    return id;
  }

  public ScreeningEntity getScreening() {
    return screening;
  }

  public String getStatus() {
    return status;
  }

  public LocalDateTime getVotingDeadline() {
    return votingDeadline;
  }

  public void close() {
    this.status = "CLOSED";
  }

  public void updateVotingDeadline(
      LocalDateTime screeningStartTime,
      LocalDateTime now) {

    if (!votingDeadline.isAfter(now)) {
      close();
    }

    this.votingDeadline = screeningStartTime.minusHours(24);

    if (!votingDeadline.isAfter(now)) {
      close();
    }
  }
}