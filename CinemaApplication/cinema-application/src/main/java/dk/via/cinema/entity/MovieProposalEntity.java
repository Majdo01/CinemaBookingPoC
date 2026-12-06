package dk.via.cinema.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "movie_proposals")
public class MovieProposalEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne
  @JoinColumn(name = "voting_session_id", nullable = false)
  private MovieVotingSessionEntity votingSession;

  @Column(name = "movie_title", nullable = false)
  private String movieTitle;

  @Column(name = "description", nullable = false)
  private String description;

  public MovieProposalEntity(
      MovieVotingSessionEntity votingSession,
      String movieTitle,
      String description) {
    this.votingSession = votingSession;
    this.movieTitle = movieTitle;
    this.description = description;
  }

  public MovieProposalEntity() {
  }

  public Long getId() {
    return id;
  }

  public MovieVotingSessionEntity getVotingSession() {
    return votingSession;
  }

  public String getMovieTitle() {
    return movieTitle;
  }

  public String getDescription() {
    return description;
  }
}
