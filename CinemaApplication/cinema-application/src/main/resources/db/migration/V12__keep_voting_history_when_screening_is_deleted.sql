-- Cancelling a screening that came from a voting session must keep the voting
-- history. The session keeps its status, proposals, votes and winning proposal;
-- only the link to the deleted screening is cleared.
--
-- The old key had no delete rule, so deleting the screening failed with a
-- foreign-key violation. ON DELETE SET NULL is the smallest correct change and
-- does not cascade into the voting tables.
ALTER TABLE movie_voting_sessions
    DROP CONSTRAINT fk_voting_sessions_screening;

ALTER TABLE movie_voting_sessions
    ADD CONSTRAINT fk_voting_sessions_screening
        FOREIGN KEY (screening_id)
            REFERENCES screenings(id)
            ON DELETE SET NULL;
