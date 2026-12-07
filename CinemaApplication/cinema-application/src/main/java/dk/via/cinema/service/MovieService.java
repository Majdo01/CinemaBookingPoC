package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.repository.MovieRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Read access to the movie catalogue, plus the one lookup every write path
 * needs: "this id must be a movie that exists".
 */
@Service
public class MovieService {

  private final MovieRepository movieRepository;

  public MovieService(MovieRepository movieRepository) {
    this.movieRepository = movieRepository;
  }

  @Transactional(readOnly = true)
  public List<MovieEntity> listMovies() {
    return movieRepository.findAllByOrderByTitleAsc();
  }

  /**
   * @return the catalogue movie with the given id
   * @throws InvalidRequestException when the id is missing, not a number in
   *                                 range, or not in the catalogue
   */
  public MovieEntity requireMovie(Long movieId) {
    if (movieId == null || movieId <= 0) {
      throw new InvalidRequestException(
          "A movie from the catalogue must be selected.");
    }

    return movieRepository.findById(movieId)
        .orElseThrow(() -> new InvalidRequestException(
            "Movie with id " + movieId + " does not exist in the catalogue."));
  }
}
