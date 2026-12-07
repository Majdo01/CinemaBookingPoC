-- Each screening slot owns its own voting session, so the 14:00, 17:00 and
-- 20:00 screenings can all have published proposals at the same time.
-- V5 enforced the opposite with a single global "one OPEN session" index.
DROP INDEX IF EXISTS uq_one_open_voting_session;

-- The proposals of a session need a deterministic order. Rows written before
-- this migration are numbered by their insertion order.
ALTER TABLE movie_proposals ADD COLUMN proposal_position INTEGER;

UPDATE movie_proposals p
SET proposal_position = ranked.proposal_position
FROM (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY voting_session_id
               ORDER BY id
           ) AS proposal_position
    FROM movie_proposals
) ranked
WHERE p.id = ranked.id;

ALTER TABLE movie_proposals ALTER COLUMN proposal_position SET NOT NULL;

ALTER TABLE movie_proposals
    ADD CONSTRAINT chk_movie_proposals_position
        CHECK (proposal_position >= 1);

-- One proposal per position inside a session, so the order cannot tie.
CREATE UNIQUE INDEX uq_movie_proposals_session_position
    ON movie_proposals (voting_session_id, proposal_position);
