package dk.via.cinema.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "movie_votes")
public class MovieVoteEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne
  @JoinColumn(name = "voting_session_id", nullable = false)
  private MovieVotingSessionEntity votingSession;

  @ManyToOne
  @JoinColumn(name = "movie_proposal_id", nullable = false)
  private MovieProposalEntity movieProposal;

  @Column(name = "student_email", nullable = false)
  private String studentEmail;

  public MovieVoteEntity(MovieProposalEntity movieProposal,
      String studentEmail) {
    this.movieProposal = movieProposal;
    this.votingSession = movieProposal.getVotingSession();
    this.studentEmail = studentEmail;
  }

  public MovieVoteEntity() {
  }

  public Long getId() {
    return id;
  }

  public MovieVotingSessionEntity getVotingSession() {
    return votingSession;
  }

  public MovieProposalEntity getMovieProposal() {
    return movieProposal;
  }

  public String getStudentEmail() {
    return studentEmail;
  }
}