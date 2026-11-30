package dk.via.cinema.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "reservations")
public class ReservationEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne
  @JoinColumn(name = "screening_id", nullable = false)
  private ScreeningEntity screening;

  @Column(name = "seat_number", nullable = false)
  private String seatNumber;

  @Column(name = "first_name", nullable = false)
  private String firstName;

  @Column(name = "last_name", nullable = false)
  private String lastName;

  /** Always trimmed and lower case; the database constraint is per screening. */
  @Column(name = "student_email", nullable = false)
  private String studentEmail;

  public ReservationEntity(
      ScreeningEntity screening,
      String seatNumber,
      String firstName,
      String lastName,
      String studentEmail) {
    this.screening = screening;
    this.seatNumber = seatNumber;
    this.firstName = firstName;
    this.lastName = lastName;
    this.studentEmail = studentEmail;
  }

  public ReservationEntity() {
  }

  public Long getId() {
    return id;
  }

  public ScreeningEntity getScreening() {
    return screening;
  }

  public String getMovieTitle() {
    return screening.getMovieTitle();
  }

  public LocalDateTime getStartTime() {
    return screening.getStartTime();
  }

  public String getSeatNumber() {
    return seatNumber;
  }

  public String getFirstName() {
    return firstName;
  }

  public String getLastName() {
    return lastName;
  }

  public String getStudentEmail() {
    return studentEmail;
  }
}
