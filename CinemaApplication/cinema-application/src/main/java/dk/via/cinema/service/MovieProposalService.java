package dk.via.cinema.service;

import dk.via.cinema.entity.MovieEntity;
import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.repository.MovieProposalRepository;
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

@Service
public class MovieProposalService {
    static final int PROPOSALS_PER_SESSION = 3;
    static final int MAX_DESCRIPTION_LENGTH = 255;

    private final MovieProposalRepository movieProposalRepository;
    private final MovieVotingSessionRepository movieVotingSessionRepository;
    private final ScreeningRepository screeningRepository;
    private final MovieService movieService;
    private final Clock clock;

    public MovieProposalService(
        MovieProposalRepository movieProposalRepository,
        MovieVotingSessionRepository movieVotingSessionRepository,
        ScreeningRepository screeningRepository,
        MovieService movieService,
        Clock clock)
    {
        this.movieProposalRepository = movieProposalRepository;
        this.movieVotingSessionRepository = movieVotingSessionRepository;
        this.screeningRepository = screeningRepository;
        this.movieService = movieService;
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

    @Transactional
    public PublishedProposals createAndPublishProposals(Long screeningId, List<MovieProposalInput> proposals) {

        if (screeningId == null || screeningId <= 0) {
            throw new InvalidRequestException("Invalid screening ID.");
        }

        if (proposals == null || proposals.size() != PROPOSALS_PER_SESSION)
        {
            throw new InvalidRequestException("Exactly three movie proposals are required.");
        }

        // Descriptions are trimmed before validation, so the checks and the
        // stored data agree.
        List<MovieProposalInput> normalisedProposals = new ArrayList<>(proposals.size());
        Set<Long> selectedMovieIds = new HashSet<>();

        for (MovieProposalInput proposal : proposals)
        {
            if (proposal == null) {
                throw new InvalidRequestException("Movie proposal cannot be empty.");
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

        ScreeningEntity screening = screeningRepository.findById(screeningId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Screening with id " + screeningId + " does not exist."));

        if (!screening.getStartTime().minusHours(24)
            .isAfter(LocalDateTime.now(clock))) {
            throw new InvalidRequestException(
                "Voting must be published more than 24 hours before the screening.");
        }

        //Check whether the screening already has a voting session. Every
        //screening slot has its own session, but a slot has only one.
        if (movieVotingSessionRepository.existsByScreening_Id(screeningId))
        {
            throw new ConflictException("A voting session already exists for this screening.");
        }

        MovieVotingSessionEntity votingSession =
                movieVotingSessionRepository.save(new MovieVotingSessionEntity(screening));

        // The position keeps the publication order the administrator chose.
        List<MovieProposalEntity> movieProposals = new ArrayList<>(PROPOSALS_PER_SESSION);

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

    @Transactional
    public MovieVotingSessionEntity closeVotingSession(Long votingSessionId) {

        if (votingSessionId == null || votingSessionId <= 0) {
            throw new InvalidRequestException("Invalid voting session ID.");
        }

        MovieVotingSessionEntity votingSession =
            movieVotingSessionRepository.findById(votingSessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "Voting session does not exist."));

        if ("CLOSED".equals(votingSession.getStatus()))
        {
            throw new ConflictException("Voting session is already closed.");
        }

        votingSession.close();

        return movieVotingSessionRepository.save(votingSession);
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

        proposal.remove();

        return movieProposalRepository.save(proposal);
    }

}
