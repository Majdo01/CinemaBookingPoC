package dk.via.cinema.repository;

import dk.via.cinema.entity.MovieVotingSessionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MovieVotingSessionRepository
    extends JpaRepository<MovieVotingSessionEntity, Long> {

    boolean existsByPlannedStartTimeAndRoom(
        LocalDateTime plannedStartTime, String room);

    boolean existsByPlannedStartTimeAndRoomAndStatus(
        LocalDateTime plannedStartTime, String room, String status);

    /**
     * Serializes the close and screening-creation decisions for one session.
     * The lock is held until the surrounding transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from MovieVotingSessionEntity session "
        + "where session.id = :id")
    Optional<MovieVotingSessionEntity> findByIdForUpdate(
        @Param("id") Long id);

    @Query("select session.id from MovieVotingSessionEntity session "
        + "where session.status = :status "
        + "and session.votingDeadline <= :now "
        + "order by session.id")
    List<Long> findIdsByStatusAndVotingDeadlineLessThanEqual(
        @Param("status") String status,
        @Param("now") LocalDateTime now);

    boolean existsByScreening_Id(Long screeningId);

    Optional<MovieVotingSessionEntity> findByScreening_Id(
        Long screeningId);

    List<MovieVotingSessionEntity>
    findByStatusOrderByPlannedStartTimeAsc(String status);

    List<MovieVotingSessionEntity>
    findAllByOrderByPlannedStartTimeDesc();
}
