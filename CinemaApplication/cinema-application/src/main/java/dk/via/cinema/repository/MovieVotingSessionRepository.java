package dk.via.cinema.repository;


import dk.via.cinema.entity.MovieVotingSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovieVotingSessionRepository extends JpaRepository<MovieVotingSessionEntity, Long>  {

    boolean existsByScreening_Id(Long screeningId);
    boolean existsByStatus(String status);

}
