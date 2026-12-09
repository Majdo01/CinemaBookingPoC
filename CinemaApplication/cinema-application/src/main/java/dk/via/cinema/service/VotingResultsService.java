package dk.via.cinema.service;

import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.repository.MovieVotingSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class VotingResultsService {

    private final MovieVotingSessionRepository movieVotingSessionRepository;
    private final MovieVoteService movieVoteService;
    private final Clock clock;

    public VotingResultsService(
        MovieVotingSessionRepository movieVotingSessionRepository,
        MovieVoteService movieVoteService,
        Clock clock) {

        this.movieVotingSessionRepository = movieVotingSessionRepository;
        this.movieVoteService = movieVoteService;
        this.clock = clock;
    }

    public record VotingSessionResult(
        Long votingSessionId,
        Long screeningId,
        LocalDateTime startTime,
        String room,
        String status,
        List<MovieVoteService.VotingResult> proposals,
        LocalDateTime votingDeadline) {
    }

    @Transactional(readOnly = true)
    public List<VotingSessionResult> getAllVotingResults() {

        List<MovieVotingSessionEntity> votingSessions =
            movieVotingSessionRepository
                .findAllByOrderByScreening_StartTimeDesc();

        List<VotingSessionResult> results = new ArrayList<>();

        LocalDateTime now = LocalDateTime.now(clock);

        for (MovieVotingSessionEntity votingSession : votingSessions) {

            ScreeningEntity screening =
                votingSession.getScreening();

            String status = votingSession.getStatus();

            // A voting session is closed when its deadline is reached.
            if ("OPEN".equals(status)
                && !votingSession.getVotingDeadline().isAfter(now)) {

                status = "CLOSED";
            }

            // Preserve all proposals and their voting results.
            List<MovieVoteService.VotingResult> proposals =
                movieVoteService.getVotingResults(
                    votingSession.getId());

            VotingSessionResult result = new VotingSessionResult(
                votingSession.getId(),
                screening.getId(),
                screening.getStartTime(),
                screening.getRoom(),
                status,
                proposals,
                votingSession.getVotingDeadline());

            results.add(result);
        }

        return results;
    }
}