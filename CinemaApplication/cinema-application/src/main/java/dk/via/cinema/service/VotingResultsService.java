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

    public VotingResultsService(MovieVotingSessionRepository movieVotingSessionRepository,
                                MovieVoteService movieVoteService)
    {
        this.movieVotingSessionRepository = movieVotingSessionRepository;
        this.movieVoteService = movieVoteService;
    }

    public record VotingSessionResult(Long votingSessionId,
                                      Long screeningId,
                                      LocalDateTime startTime,
                                      String room,
                                      String status,
                                      List<MovieVoteService.VotingResult> proposals)
    {

    }

    @Transactional(readOnly = true)
    public List<VotingSessionResult> getAllVotingResults() {

        // Retrieve all voting sessions
        List<MovieVotingSessionEntity> votingSessions =
                movieVotingSessionRepository
                        .findAllByOrderByScreening_StartTimeDesc();

        List<VotingSessionResult> results = new ArrayList<>();

        // Process each voting session
        for (MovieVotingSessionEntity votingSession : votingSessions) {

            ScreeningEntity screening =
                    votingSession.getScreening();

            // Retrieve proposals and their vote counts
            List<MovieVoteService.VotingResult> proposals =
                    movieVoteService.getVotingResults(
                            votingSession.getId());


            VotingSessionResult result = new VotingSessionResult(
                    votingSession.getId(),
                    screening.getId(),
                    screening.getStartTime(),
                    screening.getRoom(),
                    votingSession.getStatus(),
                    proposals);

            results.add(result);
        }

        return results;
    }
}
