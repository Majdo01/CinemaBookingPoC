package dk.via.cinema.service;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Serializes the decisions that share one planned screening slot.
 *
 * <p>A manual screening and a voting session live in different tables, so no
 * single unique constraint can stop both of them from taking the same slot.
 * A PostgreSQL transaction-level advisory lock gives both paths one lock per
 * slot. The lock is released automatically when the transaction ends.</p>
 */
@Component
public class ScreeningSlotLock {

    private final EntityManager entityManager;

    public ScreeningSlotLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public void lock(LocalDateTime startTime, String room) {

        entityManager
            .createNativeQuery(
                "SELECT pg_advisory_xact_lock(hashtext(:slot))")
            .setParameter("slot", startTime.toString() + "|" + room)
            .getSingleResult();
    }
}
