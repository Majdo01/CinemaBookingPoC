package dk.via.cinema.repository;

import dk.via.cinema.entity.MovieEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovieRepository extends JpaRepository<MovieEntity, Long> {

  /** The catalogue in a stable, human friendly order for the dropdowns. */
  List<MovieEntity> findAllByOrderByTitleAsc();
}
