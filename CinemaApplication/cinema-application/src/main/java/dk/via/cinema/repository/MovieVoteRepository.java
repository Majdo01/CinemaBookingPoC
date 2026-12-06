package dk.via.cinema.repository;

import dk.via.cinema.entity.MovieVoteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovieVoteRepository extends JpaRepository<MovieVoteEntity, Long> {
    boolean existsByVotingSession_IdAndStudentEmail(Long votingSessionId,
                                                    String studentEmail);

    long countByMovieProposal_Id(Long movieProposalId);
}
