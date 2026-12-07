package dk.via.cinema.entity;

import jakarta.persistence.*;

/**
 * One movie in the catalogue.
 *
 * <p>This is the only place a movie title is stored. Screenings and movie
 * proposals reference a row here, so both flows always agree on which movie
 * they mean.</p>
 */
@Entity
@Table(name = "movies")
public class MovieEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true)
  private String title;

  public MovieEntity(String title) {
    this.title = title;
  }

  public MovieEntity() {
  }

  public Long getId() {
    return id;
  }

  public String getTitle() {
    return title;
  }
}
