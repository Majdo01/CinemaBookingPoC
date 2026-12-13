-- A voting session now owns its planned screening slot, so it can be created
-- before any screening exists. The screening becomes optional: it is linked
-- back into the session only when voting has finished and the administrator
-- creates the screening from the winning proposal.
--
-- Rows written before this migration keep their old screening: the planned
-- slot is copied from it first, so no existing voting session is lost.

ALTER TABLE movie_voting_sessions
    ADD COLUMN planned_start_time TIMESTAMP(6);

UPDATE movie_voting_sessions session
SET planned_start_time = screening.start_time
FROM screenings screening
WHERE session.screening_id = screening.id;

ALTER TABLE movie_voting_sessions
    ALTER COLUMN planned_start_time SET NOT NULL;

-- The planned room. The cinema has one screening room, so historical rows get
-- the same value every other row uses.
ALTER TABLE movie_voting_sessions
    ADD COLUMN room VARCHAR(255);

UPDATE movie_voting_sessions SET room = 'Auditorium 2';

ALTER TABLE movie_voting_sessions
    ALTER COLUMN room SET NOT NULL;

ALTER TABLE movie_voting_sessions
    ADD CONSTRAINT chk_voting_sessions_room
        CHECK (room = 'Auditorium 2');

-- A voting session no longer needs a screening. The foreign key and the unique
-- constraint stay, so a screening can still be linked to at most one session.
ALTER TABLE movie_voting_sessions
    ALTER COLUMN screening_id DROP NOT NULL;

-- The proposal that won the voting, stored when the session is closed.
ALTER TABLE movie_voting_sessions
    ADD COLUMN winning_proposal_id BIGINT;

ALTER TABLE movie_voting_sessions
    ADD CONSTRAINT fk_voting_sessions_winning_proposal
        FOREIGN KEY (winning_proposal_id)
            REFERENCES movie_proposals(id);

-- One planned slot has at most one voting session, so a screening can never be
-- created twice for the same date, time and room.
ALTER TABLE movie_voting_sessions
    ADD CONSTRAINT uq_voting_sessions_planned_slot
        UNIQUE (planned_start_time, room);
