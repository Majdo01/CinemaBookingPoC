ALTER TABLE movie_voting_sessions
    ADD COLUMN voting_deadline TIMESTAMP(6);

UPDATE movie_voting_sessions session
SET voting_deadline = screening.start_time - INTERVAL '24 hours'
FROM screenings screening
WHERE session.screening_id = screening.id;

ALTER TABLE movie_voting_sessions
    ALTER COLUMN voting_deadline SET NOT NULL;

ALTER TABLE movie_proposals
    ADD COLUMN status VARCHAR(255) NOT NULL DEFAULT 'OPEN';

ALTER TABLE movie_proposals
    ADD CONSTRAINT chk_movie_proposals_status
        CHECK (status IN ('OPEN', 'REMOVED'));