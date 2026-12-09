package dk.via.cinema.service;

import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVoteEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.repository.MovieProposalRepository;
import dk.via.cinema.repository.MovieVoteRepository;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class MovieVoteService {

    private final MovieVoteRepository movieVoteRepository;
    private final MovieProposalRepository movieProposalRepository;
    private final MovieVotingSessionRepository movieVotingSessionRepository;
    private final Clock clock;

    public MovieVoteService(
        MovieVoteRepository movieVoteRepository,
        MovieProposalRepository movieProposalRepository,
        MovieVotingSessionRepository movieVotingSessionRepository,
        Clock clock) {

        this.movieVoteRepository = movieVoteRepository;
        this.movieProposalRepository = movieProposalRepository;
        this.movieVotingSessionRepository = movieVotingSessionRepository;
        this.clock = clock;
    }

    public record VotingResult(
        Long proposalId,
        Long votingSessionId,
        Long movieId,
        String movieTitle,
        String description,
        long voteCount,
        String status) {
    }

    @Transactional(readOnly = true)
    public List<VotingResult> getVotingResults(Long votingSessionId) {
        return getVotingResults(votingSessionId, false);
    }

    private List<VotingResult> getVotingResults(
        Long votingSessionId, boolean onlyOpen) {

        if (!movieVotingSessionRepository.existsById(votingSessionId)) {
            throw new ResourceNotFoundException(
                "Voting session does not exist.");
        }

        List<MovieProposalEntity> proposals =
            movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(
                votingSessionId);

        List<VotingResult> results = new ArrayList<>();

        for (MovieProposalEntity proposal : proposals) {

            if (onlyOpen && !"OPEN".equals(proposal.getStatus())) {
                continue;
            }

            long voteCount =
                movieVoteRepository.countByMovieProposal_Id(
                    proposal.getId());

            results.add(new VotingResult(
                proposal.getId(),
                votingSessionId,
                proposal.getMovieId(),
                proposal.getMovieTitle(),
                proposal.getDescription(),
                voteCount,
                proposal.getStatus()));
        }

        return results;
    }

    @Transactional(readOnly = true)
    public List<VotingResult> getOpenMovieProposals() {

        List<MovieVotingSessionEntity> openSessions =
            movieVotingSessionRepository
                .findByStatusOrderByScreening_StartTimeAsc("OPEN");

        if (openSessions.isEmpty()) {
            throw new ResourceNotFoundException(
                "No open voting session available.");
        }

        List<VotingResult> results = new ArrayList<>();

        LocalDateTime now = LocalDateTime.now(clock);

        for (MovieVotingSessionEntity openSession : openSessions) {

            // Skip sessions whose voting deadline has been reached.
            if (!openSession.getVotingDeadline().isAfter(now)) {
                continue;
            }

            // Include only active movie proposals.
            results.addAll(
                getVotingResults(openSession.getId(), true));
        }

        return results;
    }

    @Transactional
    public List<VotingResult> submitVote(
        Long movieProposalId,
        String studentEmail) {

        // Validate the proposal ID.
        if (movieProposalId == null || movieProposalId <= 0) {
            throw new InvalidRequestException(
                "Invalid movie proposal ID.");
        }

        // Validate the email.
        if (studentEmail == null || studentEmail.isBlank()) {
            throw new InvalidRequestException(
                "Email address is required.");
        }

        // Normalise the email.
        studentEmail = studentEmail.trim()
            .toLowerCase(Locale.ROOT);

        // Validate the email format.
        if (studentEmail.length() > 255 ||
            !studentEmail.matches(
                "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new InvalidRequestException(
                "Invalid email address format.");
        }

        // Retrieve the selected movie proposal.
        MovieProposalEntity movieProposal =
            movieProposalRepository.findById(movieProposalId)
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "Movie proposal does not exist."));

        // Retrieve the associated voting session.
        MovieVotingSessionEntity votingSession =
            movieProposal.getVotingSession();

        // Check the session status and voting deadline.
        if (!"OPEN".equals(votingSession.getStatus())
            || !votingSession.getVotingDeadline()
            .isAfter(LocalDateTime.now(clock))) {

            throw new InvalidRequestException(
                "The voting session is closed.");
        }

        // Check whether the movie proposal is available.
        if (!"OPEN".equals(movieProposal.getStatus())) {
            throw new InvalidRequestException(
                "The movie proposal is no longer available.");
        }

        // Check whether the student has already voted.
        if (movieVoteRepository
            .existsByVotingSession_IdAndStudentEmail(
                votingSession.getId(),
                studentEmail)) {

            throw new ConflictException(
                "You have already voted in this voting session.");
        }

        var vote = new MovieVoteEntity(
            movieProposal,
            studentEmail);

        movieVoteRepository.saveAndFlush(vote);

        return getVotingResults(votingSession.getId());
    }
}