package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.repository.MovieProposalRepository;
import dk.via.cinema.repository.MovieVoteRepository;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import dk.via.cinema.repository.ScreeningRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * The voting-first workflow.
 *
 * <p>A voting session owns its planned date, time and room, so it is created
 * before any screening exists. When voting closes, the winning proposal is
 * stored. Only then can the administrator create the screening, using the
 * winning movie and the planned slot of the session.</p>
 */
@Service
public class MovieProposalService {
    static final int MIN_PROPOSALS_PER_SESSION = 1;
    static final int MAX_PROPOSALS_PER_SESSION = 3;
    static final int MAX_DESCRIPTION_LENGTH = 255;

    static final String START_TIME_FORMAT_MESSAGE =
        "plannedStartTime must be a valid ISO-8601 local date-time, "
            + "for example 2026-12-05T21:00:00.";

    private final MovieProposalRepository movieProposalRepository;
    private final MovieVotingSessionRepository movieVotingSessionRepository;
    private final ScreeningRepository screeningRepository;
    private final MovieVoteRepository movieVoteRepository;
    private final MovieService movieService;
    private final ScreeningSlotLock screeningSlotLock;
    private final Clock clock;

    public MovieProposalService(
        MovieProposalRepository movieProposalRepository,
        MovieVotingSessionRepository movieVotingSessionRepository,
        ScreeningRepository screeningRepository,
        MovieVoteRepository movieVoteRepository,
        MovieService movieService,
        ScreeningSlotLock screeningSlotLock,
        Clock clock)
    {
        this.movieProposalRepository = movieProposalRepository;
        this.movieVotingSessionRepository = movieVotingSessionRepository;
        this.screeningRepository = screeningRepository;
        this.movieVoteRepository = movieVoteRepository;
        this.movieService = movieService;
        this.screeningSlotLock = screeningSlotLock;
        this.clock = clock;
    }

    /**
     * One proposal: a movie from the catalogue and the text the students read.
     * The title is never entered by hand - it comes from the catalogue record.
     */
    public record MovieProposalInput(Long movieId, String description)
    {

    }

    /**
     * The session that was created, together with the proposals that were
     * stored for it. Both are returned so the caller can answer with the data
     * that is actually in the database instead of guessing it.
     */
    public record PublishedProposals(
            MovieVotingSessionEntity votingSession,
            List<MovieProposalEntity> proposals)
    {

    }

    /**
     * Creates a voting session for a planned slot and publishes its proposals.
     * No screening is read or created here: the slot is stored on the session.
     *
     * @param rawStartTime the planned start time, ISO-8601 local date-time
     * @param rawRoom      the planned room; blank and "Auditorium 2" are the
     *                     only accepted values, because the cinema has one room
     */
    @Transactional
    public PublishedProposals createAndPublishProposals(
        String rawStartTime,
        String rawRoom,
        List<MovieProposalInput> proposals) {

        LocalDateTime plannedStartTime = parsePlannedStartTime(rawStartTime);
        String room = requireRoom(rawRoom);

        if (proposals == null || proposals.isEmpty())
        {
            throw new InvalidRequestException(
                "At least one movie proposal is required.");
        }

        if (proposals.size() > MAX_PROPOSALS_PER_SESSION)
        {
            throw new InvalidRequestException(
                "No more than three movie proposals are allowed.");
        }

        // Descriptions are trimmed before validation, so the checks and the
        // stored data agree.
        List<MovieProposalInput> normalisedProposals =
            new ArrayList<>(proposals.size());
        Set<Long> selectedMovieIds = new HashSet<>();

        for (MovieProposalInput proposal : proposals)
        {
            if (proposal == null) {
                throw new InvalidRequestException(
                    "Movie proposal cannot be empty.");
            }

            if (proposal.movieId() == null || proposal.movieId() <= 0) {
                throw new InvalidRequestException(
                        "A movie from the catalogue must be selected for every proposal.");
            }

            // The database also rejects this, but a readable message beats a
            // constraint violation.
            if (!selectedMovieIds.add(proposal.movieId())) {
                throw new InvalidRequestException(
                        "The same movie cannot be proposed twice in one voting session.");
            }

            String description = proposal.description() == null
                    ? ""
                    : proposal.description().trim();

            if (description.isEmpty())
            {
                throw new InvalidRequestException("Movie description is required.");
            }

            if (description.length() > MAX_DESCRIPTION_LENGTH)
            {
                throw new InvalidRequestException(
                        "A description cannot exceed 255 characters.");
            }

            normalisedProposals.add(
                    new MovieProposalInput(proposal.movieId(), description));
        }

        // Every proposal must point at a real catalogue row.
        Map<Long, MovieEntity> moviesById = new HashMap<>();

        for (MovieProposalInput proposal : normalisedProposals) {
            moviesById.put(
                    proposal.movieId(),
                    movieService.requireMovie(proposal.movieId()));
        }

        // Proposals must be published more than 24 hours before the planned
        // screening, so students have at least one day to vote.
        if (!plannedStartTime.minusHours(24)
            .isAfter(LocalDateTime.now(clock))) {
            throw new InvalidRequestException(
                "Voting must be published more than 24 hours before the planned screening.");
        }

        // Manual screening creation takes the same slot lock, so the checks
        // below cannot race with it or with another session publication.
        screeningSlotLock.lock(plannedStartTime, room);

        // One planned slot has at most one voting session.
        if (movieVotingSessionRepository
            .existsByPlannedStartTimeAndRoom(plannedStartTime, room))
        {
            throw new ConflictException(
                "A voting session already exists for this planned screening slot.");
        }

        // The slot may already be booked by a manually created screening.
        if (screeningRepository.existsByStartTimeAndRoom(
            plannedStartTime, room))
        {
            throw new ConflictException(
                "A screening already exists in this planned screening slot.");
        }

        MovieVotingSessionEntity votingSession =
                movieVotingSessionRepository.save(
                    new MovieVotingSessionEntity(plannedStartTime, room));

        // The position keeps the publication order the administrator chose.
        List<MovieProposalEntity> movieProposals =
            new ArrayList<>(normalisedProposals.size());

        int position = 1;

        for (MovieProposalInput proposal : normalisedProposals)
        {
            MovieProposalEntity movieProposal =
                    new MovieProposalEntity(
                            votingSession,
                            moviesById.get(proposal.movieId()),
                            proposal.description(),
                            position);

            movieProposals.add(movieProposal);
            position++;
        }

        // One transaction: a failure here also rolls back the session.
        movieProposalRepository.saveAll(movieProposals);

        return new PublishedProposals(votingSession, movieProposals);
    }

    /**
     * Closes the session and stores the winning proposal.
     *
     * <p>The winner is the open proposal with the most votes. When two
     * proposals share the highest count, the one with the lowest
     * proposal_position wins. A session without votes has no winner.</p>
     */
    @Transactional
    public MovieVotingSessionEntity closeVotingSession(Long votingSessionId) {

        if (votingSessionId == null || votingSessionId <= 0) {
            throw new InvalidRequestException("Invalid voting session ID.");
        }

        MovieVotingSessionEntity votingSession =
            movieVotingSessionRepository.findByIdForUpdate(votingSessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Voting session does not exist."));

        if (votingSession.isClosed())
        {
            throw new ConflictException("Voting session is already closed.");
        }

        votingSession.determineWinner(findWinner(votingSessionId));
        votingSession.close();

        return movieVotingSessionRepository.save(votingSession);
    }

    /**
     * Creates the real screening from the winning proposal of a closed voting
     * session, using the planned date, time and room of the session.
     */
    @Transactional
    public ScreeningEntity createScreeningFromWinner(Long votingSessionId) {

        if (votingSessionId == null || votingSessionId <= 0) {
            throw new InvalidRequestException("Invalid voting session ID.");
        }

        MovieVotingSessionEntity votingSession =
            movieVotingSessionRepository.findByIdForUpdate(votingSessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Voting session does not exist."));

        // A session whose deadline has passed is closed here, inside the same
        // transaction and under the row lock. This stores the winner before
        // the screening is created.
        closeIfExpired(votingSession);

        if (!votingSession.isClosed())
        {
            throw new ConflictException(
                "Voting must be closed before a screening can be created.");
        }

        if (votingSession.getScreening() != null)
        {
            throw new ConflictException(
                "A screening has already been created for this voting session.");
        }

        MovieProposalEntity winner = votingSession.getWinningProposal();

        if (winner == null)
        {
            throw new ConflictException(
                "The voting session has no winning proposal.");
        }

        if ("REMOVED".equals(winner.getStatus()))
        {
            throw new ConflictException(
                "The winning proposal has been removed.");
        }

        LocalDateTime startTime = votingSession.getPlannedStartTime();
        String room = votingSession.getRoom();

        if (!startTime.isAfter(LocalDateTime.now(clock)))
        {
            throw new ConflictException(
                "The planned screening time has already passed.");
        }

        // Serialize against manual screening creation for the same slot.
        screeningSlotLock.lock(startTime, room);

        if (screeningRepository.existsByStartTimeAndRoom(startTime, room))
        {
            throw new ConflictException("The selected time is already booked.");
        }

        ScreeningEntity screening = screeningRepository.save(
            new ScreeningEntity(winner.getMovie(), startTime, room));

        votingSession.linkScreening(screening);
        movieVotingSessionRepository.save(votingSession);

        return screening;
    }

    @Transactional
    public MovieProposalEntity removeMovieProposal(Long proposalId) {

        if (proposalId == null || proposalId <= 0) {
            throw new InvalidRequestException("Invalid movie proposal ID.");
        }

        MovieProposalEntity proposal =
            movieProposalRepository.findById(proposalId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Movie proposal does not exist."));

        if ("REMOVED".equals(proposal.getStatus()))
        {
            throw new ConflictException("Movie proposal is already removed.");
        }

        // The winner is fixed when voting closes, so a proposal from a closed
        // session must not change afterwards.
        if (proposal.getVotingSession() != null
            && proposal.getVotingSession().isClosed())
        {
            throw new ConflictException(
                "A proposal cannot be removed after voting has closed.");
        }

        proposal.remove();

        return movieProposalRepository.save(proposal);
    }

    /**
     * Closes every session whose deadline has passed and stores its winner.
     *
     * <p>The read paths call this before they answer, so an expired session is
     * persisted as CLOSED instead of only being displayed as closed. Each
     * session is locked in turn, so two concurrent callers cannot determine a
     * different winner.</p>
     */
    @Transactional
    public void closeExpiredSessions() {

        List<Long> expiredSessionIds =
            movieVotingSessionRepository
                .findIdsByStatusAndVotingDeadlineLessThanEqual(
                    "OPEN", LocalDateTime.now(clock));

        for (Long sessionId : expiredSessionIds)
        {
            closeExpiredSession(sessionId);
        }
    }

    @Transactional
    public void closeExpiredSession(Long votingSessionId) {

        MovieVotingSessionEntity votingSession =
            movieVotingSessionRepository.findByIdForUpdate(votingSessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Voting session does not exist."));

        closeIfExpired(votingSession);
    }

    /**
     * Closes the session when its deadline has passed. The caller must hold the
     * pessimistic row lock, so the status and the winner are read and written
     * once.
     */
    private void closeIfExpired(MovieVotingSessionEntity votingSession) {

        if (!"OPEN".equals(votingSession.getStatus()))
        {
            return;
        }

        if (votingSession.getVotingDeadline()
            .isAfter(LocalDateTime.now(clock)))
        {
            return;
        }

        votingSession.determineWinner(
            findWinner(votingSession.getId()));
        votingSession.close();
        movieVotingSessionRepository.save(votingSession);
    }

    /**
     * Reads the proposals in their publication order and returns the eligible
     * one with the most votes. A removed proposal is skipped. A tie goes to the
     * proposal that was published first (lowest position).
     */
    private MovieProposalEntity findWinner(Long votingSessionId) {

        List<MovieProposalEntity> proposals =
            movieProposalRepository
                .findByVotingSession_IdOrderByPositionAsc(votingSessionId);

        MovieProposalEntity winner = null;
        long highestVoteCount = 0;

        for (MovieProposalEntity proposal : proposals) {

            if (!"OPEN".equals(proposal.getStatus())) {
                continue;
            }

            long voteCount =
                movieVoteRepository.countByMovieProposal_Id(proposal.getId());

            // A strictly greater count is needed, so the proposal with the
            // lowest position keeps the win when the counts are equal.
            if (voteCount > highestVoteCount) {
                highestVoteCount = voteCount;
                winner = proposal;
            }
        }

        return winner;
    }

    private static LocalDateTime parsePlannedStartTime(String rawStartTime) {

        String value = rawStartTime == null ? "" : rawStartTime.trim();

        if (value.isEmpty())
        {
            throw new InvalidRequestException(START_TIME_FORMAT_MESSAGE);
        }

        try
        {
            // LocalDateTime.parse rejects a trailing offset or "Z", which is
            // what the project wants: the C# client sends a zone-less time.
            return LocalDateTime.parse(value);
        }
        catch (DateTimeParseException exception)
        {
            throw new InvalidRequestException(START_TIME_FORMAT_MESSAGE);
        }
    }

    private static String requireRoom(String rawRoom) {

        String room = rawRoom == null ? "" : rawRoom.trim();

        if (room.isEmpty())
        {
            return ScreeningService.AUDITORIUM_NAME;
        }

        if (!room.equalsIgnoreCase(ScreeningService.AUDITORIUM_NAME))
        {
            throw new InvalidRequestException(
                "The cinema has only one screening room: "
                    + ScreeningService.AUDITORIUM_NAME + ".");
        }

        return ScreeningService.AUDITORIUM_NAME;
    }
}
