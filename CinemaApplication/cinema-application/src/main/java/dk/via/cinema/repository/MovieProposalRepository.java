package dk.via.cinema.repository;

import dk.via.cinema.entity.MovieProposalEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovieProposalRepository extends JpaRepository<MovieProposalEntity, Long> {
    List<MovieProposalEntity> findByVotingSession_IdOrderByPositionAsc(Long votingSessionId);
}
