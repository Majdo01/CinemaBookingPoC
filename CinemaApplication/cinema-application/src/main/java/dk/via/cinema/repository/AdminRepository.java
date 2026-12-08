package dk.via.cinema.repository;

import dk.via.cinema.entity.AdminEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Administrator accounts. Lookups are case-insensitive because the email is
 * normalised to lower case before it is stored and before it is looked up.
 */
public interface AdminRepository extends JpaRepository<AdminEntity, Long> {

  Optional<AdminEntity> findByEmailIgnoreCase(String email);

  boolean existsByEmailIgnoreCase(String email);
}
