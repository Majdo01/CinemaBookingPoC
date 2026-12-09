package dk.via.cinema.repository;

import dk.via.cinema.entity.MovieVotingSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MovieVotingSessionRepository
    extends JpaRepository<MovieVotingSessionEntity, Long> {

    boolean existsByScreening_Id(Long screeningId);

    Optional<MovieVotingSessionEntity> findByScreening_Id(
        Long screeningId);

    List<MovieVotingSessionEntity>
    findByStatusOrderByScreening_StartTimeAsc(String status);

    List<MovieVotingSessionEntity>
    findAllByOrderByScreening_StartTimeDesc();
}