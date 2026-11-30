-- Student details on a reservation.
--
-- V3 created seat reservations without knowing who reserved them. A student
-- now reserves one seat for themselves, so every reservation stores the
-- student's first name, last name and email address.
--
-- One student may reserve only one seat per screening, so
-- (screening_id, student_email) is unique. The application trims and
-- lower-cases the address before storing and checking it, which is what makes
-- that constraint case-insensitive ("Ada@VIA.dk" and "ada@via.dk" are the same
-- student).
--
-- The existing primary key, the foreign key to screenings and the unique
-- constraint on (screening_id, seat_number) are kept as they are.

ALTER TABLE reservations
    ADD COLUMN first_name    VARCHAR(255),
    ADD COLUMN last_name     VARCHAR(255),
    ADD COLUMN student_email VARCHAR(255);

-- Reservations created before this migration have no owner. They are kept and
-- given a per-row placeholder address, so the NOT NULL columns below still
-- hold and every student address stays genuinely unique.
UPDATE reservations
SET first_name    = 'Legacy',
    last_name     = 'Reservation',
    student_email = 'legacy-reservation-' || id || '@example.invalid'
WHERE first_name IS NULL;

-- Normalise any address that did not come through the application.
UPDATE reservations
SET student_email = lower(trim(student_email));

ALTER TABLE reservations
    ALTER COLUMN first_name    SET NOT NULL,
    ALTER COLUMN last_name     SET NOT NULL,
    ALTER COLUMN student_email SET NOT NULL;

ALTER TABLE reservations
    ADD CONSTRAINT uq_reservations_screening_student_email
        UNIQUE (screening_id, student_email);
