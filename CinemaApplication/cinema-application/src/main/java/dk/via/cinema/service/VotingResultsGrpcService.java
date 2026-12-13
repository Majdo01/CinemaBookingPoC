package dk.via.cinema.service;

import dk.via.cinema.grpc.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class VotingResultsGrpcService
    extends VotingResultsServiceGrpc.VotingResultsServiceImplBase {

    private static final Logger log =
        LoggerFactory.getLogger(VotingResultsGrpcService.class);

    private final VotingResultsService votingResultsService;

    public VotingResultsGrpcService(
        VotingResultsService votingResultsService) {

        this.votingResultsService = votingResultsService;
    }

    private VotingResult toProto(
        MovieVoteService.VotingResult result) {

        return VotingResult.newBuilder()
            .setProposalId(result.proposalId())
            .setVotingSessionId(result.votingSessionId())
            .setMovieId(result.movieId() == null
                ? 0L : result.movieId())
            .setMovieTitle(result.movieTitle())
            .setDescription(result.description())
            .setVoteCount(result.voteCount())
            .setStatus(result.status())
            .build();
    }

    private VotingSessionResult toProto(
        VotingResultsService.VotingSessionResult result) {

        VotingSessionResult.Builder response =
            VotingSessionResult.newBuilder()
                .setVotingSessionId(result.votingSessionId())
                .setScreeningId(result.screeningId())
                .setStartTime(result.startTime().toString())
                .setRoom(result.room())
                .setStatus(result.status())
                .setVotingDeadline(
                    result.votingDeadline().toString())
                .setWinnerProposalId(
                    result.winnerProposalId() == null
                        ? 0L : result.winnerProposalId())
                .setWinnerMovieId(
                    result.winnerMovieId() == null
                        ? 0L : result.winnerMovieId())
                .setWinnerMovieTitle(
                    result.winnerMovieTitle() == null
                        ? "" : result.winnerMovieTitle());

        for (MovieVoteService.VotingResult proposal
            : result.proposals()) {

            response.addProposals(toProto(proposal));
        }

        return response.build();
    }

    @Override
    public void getAllVotingResults(
        GetAllVotingResultsRequest request,
        StreamObserver<GetAllVotingResultsResponse> responseObserver) {

        try {

            List<VotingResultsService.VotingSessionResult> results =
                votingResultsService.getAllVotingResults();

            GetAllVotingResultsResponse.Builder response =
                GetAllVotingResultsResponse.newBuilder();

            for (VotingResultsService.VotingSessionResult result
                : results) {

                response.addSessions(toProto(result));
            }

            responseObserver.onNext(response.build());
            responseObserver.onCompleted();

        } catch (DataAccessResourceFailureException exception) {

            log.error("Database unavailable", exception);

            responseObserver.onError(
                Status.UNAVAILABLE
                    .withDescription("Database is unavailable.")
                    .asRuntimeException());

        } catch (Exception exception) {

            log.error("Retrieving voting results failed", exception);

            responseObserver.onError(
                Status.INTERNAL
                    .withDescription(
                        "Voting results could not be retrieved.")
                    .asRuntimeException());
        }
    }
}