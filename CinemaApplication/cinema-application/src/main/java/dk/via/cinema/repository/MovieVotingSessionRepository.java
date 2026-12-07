package dk.via.cinema.repository;


import dk.via.cinema.entity.MovieVotingSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovieVotingSessionRepository extends JpaRepository<MovieVotingSessionEntity, Long>  {

    boolean existsByScreening_Id(Long screeningId);

    // Every screening slot has its own voting session, so more than one
    // session can be open; the earliest screening comes first.
    List<MovieVotingSessionEntity> findByStatusOrderByScreening_StartTimeAsc(String status);

    List<MovieVotingSessionEntity>
    findAllByOrderByScreening_StartTimeDesc();
}
