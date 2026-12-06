package dk.via.cinema.entity;

import jakarta.persistence.*;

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

  public MovieVotingSessionEntity(ScreeningEntity screening) {
    this.screening = screening;
    this.status = "OPEN";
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
}