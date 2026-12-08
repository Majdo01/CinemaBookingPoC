package dk.via.cinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "screenings")
public class ScreeningEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "movie_title", nullable = false)
  private String movieTitle;

  // The catalogue movie this screening shows. Nullable only so rows written
  // before the catalogue existed (and test fixtures) still load; every
  // screening created through the service sets it.
  @ManyToOne
  @JoinColumn(name = "movie_id")
  private MovieEntity movie;

  @Column(name = "start_time", nullable = false)
  private LocalDateTime startTime;

  @Column(nullable = false)
  private String room;

  public ScreeningEntity(String movieTitle, LocalDateTime startTime, String room){
    this.movieTitle = movieTitle;
    this.startTime = startTime;
    this.room = room;
  }

  public ScreeningEntity(MovieEntity movie, LocalDateTime startTime, String room){
    this.movie = movie;
    this.movieTitle = movie.getTitle();
    this.startTime = startTime;
    this.room = room;
  }

  public ScreeningEntity() {
  }

  public Long getId() {
    return id;
  }

  public MovieEntity getMovie() {
    return movie;
  }

  public Long getMovieId() {
    return movie == null ? null : movie.getId();
  }

  public String getMovieTitle() {
    return movie == null ? movieTitle : movie.getTitle();
  }

  public LocalDateTime getStartTime() {
    return startTime;
  }

  public String getRoom() {
    return room;
  }

  public void updateDetails(MovieEntity movie,
      LocalDateTime startTime) {
    this.movie = movie;
    this.movieTitle = movie.getTitle();
    this.startTime = startTime;
  }
}
