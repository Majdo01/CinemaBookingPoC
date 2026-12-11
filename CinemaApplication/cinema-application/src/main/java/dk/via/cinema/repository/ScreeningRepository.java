package dk.via.cinema.repository;

import dk.via.cinema.entity.ScreeningEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface ScreeningRepository
    extends JpaRepository<ScreeningEntity, Long> {

  boolean existsByStartTimeAndRoom(
      LocalDateTime startTime, String room);

  boolean existsByStartTimeAndRoomAndIdNot(
      LocalDateTime startTime, String room, Long id);
}