package dk.via.cinema.service;

import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class VotingResultsService {

    private final MovieVotingSessionRepository movieVotingSessionRepository;
    private final MovieVoteService movieVoteService;
    private final MovieProposalService movieProposalService;

    public VotingResultsService(
        MovieVotingSessionRepository movieVotingSessionRepository,
        MovieVoteService movieVoteService,
        MovieProposalService movieProposalService) {

        this.movieVotingSessionRepository = movieVotingSessionRepository;
        this.movieVoteService = movieVoteService;
        this.movieProposalService = movieProposalService;
    }

    /**
     * One voting session and its result. The slot comes from the session
     * itself. screeningId is 0 while no screening has been created yet.
     */
    public record VotingSessionResult(
        Long votingSessionId,
        Long screeningId,
        LocalDateTime startTime,
        String room,
        String status,
        List<MovieVoteService.VotingResult> proposals,
        LocalDateTime votingDeadline,
        Long winnerProposalId,
        Long winnerMovieId,
        String winnerMovieTitle) {
    }

    /**
     * Returns every session. Expired sessions are closed first, in this
     * transaction, so the stored status, the stored winner and the answer
     * always agree.
     */
    @Transactional
    public List<VotingSessionResult> getAllVotingResults() {

        movieProposalService.closeExpiredSessions();

        List<MovieVotingSessionEntity> votingSessions =
            movieVotingSessionRepository
                .findAllByOrderByPlannedStartTimeDesc();

        List<VotingSessionResult> results = new ArrayList<>();

        for (MovieVotingSessionEntity votingSession : votingSessions) {

            ScreeningEntity screening = votingSession.getScreening();

            // Preserve all proposals and their voting results.
            List<MovieVoteService.VotingResult> proposals =
                movieVoteService.getVotingResults(
                    votingSession.getId());

            VotingSessionResult result = new VotingSessionResult(
                votingSession.getId(),
                screening == null ? 0L : screening.getId(),
                votingSession.getPlannedStartTime(),
                votingSession.getRoom(),
                votingSession.getStatus(),
                proposals,
                votingSession.getVotingDeadline(),
                votingSession.getWinningProposalId() == null
                    ? 0L : votingSession.getWinningProposalId(),
                votingSession.getWinningMovieId() == null
                    ? 0L : votingSession.getWinningMovieId(),
                votingSession.getWinningMovieTitle() == null
                    ? "" : votingSession.getWinningMovieTitle());

            results.add(result);
        }

        return results;
    }
}
