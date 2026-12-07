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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class MovieVoteService {
    private final MovieVoteRepository movieVoteRepository;
    private final MovieProposalRepository movieProposalRepository;
    private  final MovieVotingSessionRepository movieVotingSessionRepository;

    public MovieVoteService(MovieVoteRepository movieVoteRepository,
                            MovieProposalRepository movieProposalRepository,
                            MovieVotingSessionRepository movieVotingSessionRepository)
    {
        this.movieVoteRepository = movieVoteRepository;
        this.movieProposalRepository = movieProposalRepository;
        this.movieVotingSessionRepository = movieVotingSessionRepository;
    }

    public record VotingResult(
            Long proposalId,
            Long votingSessionId,
            Long movieId,
            String movieTitle,
            String description,
            long voteCount)
    {}

    @Transactional(readOnly = true)
    public List<VotingResult> getVotingResults(Long votingSessionId) {

        if (!movieVotingSessionRepository.existsById(votingSessionId)) {
            throw new ResourceNotFoundException(
                    "Voting session does not exist.");
        }

        List<MovieProposalEntity> proposals =
                movieProposalRepository.findByVotingSession_IdOrderByPositionAsc(
                        votingSessionId);

        List<VotingResult> results = new ArrayList<>();

        for (MovieProposalEntity proposal : proposals) {

            long voteCount =
                    movieVoteRepository.countByMovieProposal_Id(
                            proposal.getId());

            results.add(new VotingResult(
                    proposal.getId(),
                    votingSessionId,
                    proposal.getMovieId(),
                    proposal.getMovieTitle(),
                    proposal.getDescription(),
                    voteCount));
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

        // Every screening slot has its own voting session, so several sessions
        // can be open at the same time; the earliest screening comes first.
        List<VotingResult> results = new ArrayList<>();

        for (MovieVotingSessionEntity openSession : openSessions) {
            results.addAll(getVotingResults(openSession.getId()));
        }

        return results;
    }

    @Transactional
    public List<VotingResult> submitVote(
            Long movieProposalId,
            String studentEmail) {

        // Validate the proposal ID
        if (movieProposalId == null || movieProposalId <= 0) {
            throw new InvalidRequestException(
                    "Invalid movie proposal ID.");
        }

        // Validate the email
        if (studentEmail == null || studentEmail.isBlank()) {
            throw new InvalidRequestException(
                    "Email address is required.");
        }

        // Normalise the email
        studentEmail = studentEmail.trim()
                .toLowerCase(Locale.ROOT);

        // Validate the email format
        if (studentEmail.length() > 255 ||
                !studentEmail.matches(
                        "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new InvalidRequestException(
                    "Invalid email address format.");
        }

        // Retrieve the selected movie proposal
        MovieProposalEntity movieProposal =
                movieProposalRepository.findById(movieProposalId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Movie proposal does not exist."));

        // Retrieve the associated voting session
        MovieVotingSessionEntity votingSession =
                movieProposal.getVotingSession();

        // Check whether the voting session is open
        if (!"OPEN".equals(votingSession.getStatus())) {
            throw new InvalidRequestException(
                    "The voting session is closed.");
        }

        // Check whether the student has already voted
        if (movieVoteRepository
                .existsByVotingSession_IdAndStudentEmail(
                        votingSession.getId(),
                        studentEmail)) {

            throw new ConflictException(
                    "You have already voted in this voting session.");
        }


        var vote =
                new MovieVoteEntity(
                        movieProposal,
                        studentEmail);


        movieVoteRepository.saveAndFlush(vote);


        return getVotingResults(votingSession.getId());
    }
}
