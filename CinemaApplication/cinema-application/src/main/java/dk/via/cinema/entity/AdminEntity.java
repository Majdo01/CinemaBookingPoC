package dk.via.cinema.entity;

import jakarta.persistence.*;

/**
 * An administrator account.
 *
 * <p>Only administrators have accounts; students stay anonymous, so this is the
 * only table that stores a login. The password is never stored or compared in
 * plain text: {@code passwordHash} holds a BCrypt hash produced by
 * {@code AdminAuthenticationService}, which is also the only code that checks a
 * submitted password against it.</p>
 */
@Entity
@Table(name = "administrators")
public class AdminEntity {

  /** The only role an account in this table can have. */
  public static final String ROLE_ADMIN = "ADMIN";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** Stored trimmed and lower case, so one address has one account. */
  @Column(nullable = false, unique = true)
  private String email;

  /** BCrypt hash (60 characters), never the password itself. */
  @Column(name = "password_hash", nullable = false, length = 100)
  private String passwordHash;

  @Column(nullable = false, length = 32)
  private String role;

  public AdminEntity(String email, String passwordHash, String role) {
    this.email = email;
    this.passwordHash = passwordHash;
    this.role = role;
  }

  public AdminEntity() {
  }

  public Long getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public String getRole() {
    return role;
  }

  public boolean isAdmin() {
    return ROLE_ADMIN.equals(role);
  }

  /** Used when an existing account is given a new password. */
  public void changePasswordHash(String passwordHash) {
    this.passwordHash = passwordHash;
  }
}
