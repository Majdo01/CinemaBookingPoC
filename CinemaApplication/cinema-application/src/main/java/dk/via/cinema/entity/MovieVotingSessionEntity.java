package dk.via.cinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One voting session for one planned screening slot.
 *
 * <p>The session owns the planned date, time and room, so it can exist before
 * any screening is created. The screening is linked only after voting has
 * finished and the administrator creates it from the winning proposal.</p>
 */
@Entity
@Table(name = "movie_voting_sessions")
public class MovieVotingSessionEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // The screening that was created from this session's winning proposal.
  // Null until voting is closed and the administrator creates the screening.
  @OneToOne
  @JoinColumn(name = "screening_id", unique = true)
  private ScreeningEntity screening;

  // The proposal with the most votes when the session was closed. Removed
  // proposals can never be stored here.
  @ManyToOne
  @JoinColumn(name = "winning_proposal_id")
  private MovieProposalEntity winningProposal;

  @Column(name = "planned_start_time", nullable = false)
  private LocalDateTime plannedStartTime;

  @Column(name = "room", nullable = false)
  private String room;

  @Column(name = "status", nullable = false)
  private String status;

  @Column(name = "voting_deadline", nullable = false)
  private LocalDateTime votingDeadline;

  public MovieVotingSessionEntity(
      LocalDateTime plannedStartTime,
      String room) {
    this.plannedStartTime = plannedStartTime;
    this.room = room;
    this.status = "OPEN";
    this.votingDeadline = plannedStartTime.minusHours(24);
  }

  public MovieVotingSessionEntity() {
  }

  public Long getId() {
    return id;
  }

  public ScreeningEntity getScreening() {
    return screening;
  }

  public Long getScreeningId() {
    return screening == null ? null : screening.getId();
  }

  public MovieProposalEntity getWinningProposal() {
    return winningProposal;
  }

  public Long getWinningProposalId() {
    return winningProposal == null ? null : winningProposal.getId();
  }

  public Long getWinningMovieId() {
    return winningProposal == null
        ? null : winningProposal.getMovieId();
  }

  public String getWinningMovieTitle() {
    return winningProposal == null
        ? null : winningProposal.getMovieTitle();
  }

  public LocalDateTime getPlannedStartTime() {
    return plannedStartTime;
  }

  public String getRoom() {
    return room;
  }

  public String getStatus() {
    return status;
  }

  public boolean isClosed() {
    return "CLOSED".equals(status);
  }

  public LocalDateTime getVotingDeadline() {
    return votingDeadline;
  }

  public void linkScreening(ScreeningEntity screening) {
    this.screening = screening;
  }

  public void unlinkScreening() {
    this.screening = null;
  }

  public void determineWinner(MovieProposalEntity winner) {
    this.winningProposal = winner;
  }

  public void close() {
    this.status = "CLOSED";
  }

  public void updateVotingDeadline(
      LocalDateTime plannedStartTime,
      LocalDateTime now) {

    if (!votingDeadline.isAfter(now)) {
      close();
    }

    this.plannedStartTime = plannedStartTime;
    this.votingDeadline = plannedStartTime.minusHours(24);

    if (!votingDeadline.isAfter(now)) {
      close();
    }
  }
}
