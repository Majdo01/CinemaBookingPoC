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

  // The catalogue movie that is proposed. Votes reference this proposal, so a
  // winning proposal keeps the exact movie a screening must be created for.
  @ManyToOne
  @JoinColumn(name = "movie_id", nullable = false)
  private MovieEntity movie;

  @Column(name = "description", nullable = false)
  private String description;

  // 1-based position of the proposal inside its voting session. The database
  // has a unique index on (voting_session_id, proposal_position), so reading
  // the proposals ordered by this column is deterministic.
  @Column(name = "proposal_position", nullable = false)
  private int position;

  @Column(name = "status", nullable = false)
  private String status;

  public MovieProposalEntity(
      MovieVotingSessionEntity votingSession,
      MovieEntity movie,
      String description,
      int position) {
    this.votingSession = votingSession;
    this.movie = movie;
    this.description = description;
    this.position = position;
    this.status = "OPEN";
  }

  public MovieProposalEntity() {
  }

  public Long getId() {
    return id;
  }

  public MovieVotingSessionEntity getVotingSession() {
    return votingSession;
  }

  public MovieEntity getMovie() {
    return movie;
  }

  public Long getMovieId() {
    return movie == null ? null : movie.getId();
  }

  public String getMovieTitle() {
    return movie == null ? null : movie.getTitle();
  }

  public String getDescription() {
    return description;
  }

  public int getPosition() {
    return position;
  }

  public String getStatus() {
    return status;
  }

  public void remove() {
    this.status = "REMOVED";
  }
}
