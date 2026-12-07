package dk.via.cinema.service;

import dk.via.cinema.grpc.*;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import org.springframework.stereotype.Service;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;



@Service
public class MovieVoteGrpcService extends MovieVoteServiceGrpc.MovieVoteServiceImplBase {
    private static final Logger log =
            LoggerFactory.getLogger(MovieVoteGrpcService.class);

    private final MovieVoteService movieVoteService;

    public MovieVoteGrpcService(MovieVoteService movieVoteService)
    {
        this.movieVoteService = movieVoteService;
    }

    private VotingResult toProto(
            MovieVoteService.VotingResult result) {

        return VotingResult.newBuilder()
                .setProposalId(result.proposalId())
                .setVotingSessionId(result.votingSessionId())
                .setMovieId(result.movieId() == null ? 0L : result.movieId())
                .setMovieTitle(result.movieTitle())
                .setDescription(result.description())
                .setVoteCount(result.voteCount())
                .build();
    }

    @Override
    public void getOpenMovieProposals(
            GetOpenMovieProposalsRequest request,
            StreamObserver<GetOpenMovieProposalsResponse> responseObserver) {

        try {
            List<MovieVoteService.VotingResult> proposals =
                    movieVoteService.getOpenMovieProposals();

            GetOpenMovieProposalsResponse.Builder response =
                    GetOpenMovieProposalsResponse.newBuilder();

            for (MovieVoteService.VotingResult proposal : proposals) {
                response.addProposals(toProto(proposal));
            }

            responseObserver.onNext(response.build());
            responseObserver.onCompleted();

        } catch (ResourceNotFoundException exception) {

            responseObserver.onError(
                    Status.NOT_FOUND
                            .withDescription(exception.getMessage())
                            .asRuntimeException());

        } catch (Exception exception) {

            handleError(exception, responseObserver);
        }
    }

    @Override
    public void submitVote(
            SubmitVoteRequest request,
            StreamObserver<SubmitVoteResponse> responseObserver) {

        try {
            List<MovieVoteService.VotingResult> results =
                    movieVoteService.submitVote(
                            request.getMovieProposalId(),
                            request.getStudentEmail());

            SubmitVoteResponse.Builder response =
                    SubmitVoteResponse.newBuilder()
                            .setSuccess(true)
                            .setMessage("Vote submitted successfully.");

            for (MovieVoteService.VotingResult result : results) {
                response.addResults(toProto(result));
            }

            responseObserver.onNext(response.build());
            responseObserver.onCompleted();

        } catch (Exception exception) {

            handleError(exception, responseObserver);
        }
    }

    @Override
    public void getVotingResults(
            GetVotingResultsRequest request,
            StreamObserver<GetVotingResultsResponse> responseObserver) {

        try {
            List<MovieVoteService.VotingResult> results =
                    movieVoteService.getVotingResults(
                            request.getVotingSessionId());

            GetVotingResultsResponse.Builder response =
                    GetVotingResultsResponse.newBuilder();

            for (MovieVoteService.VotingResult result : results) {
                response.addResults(toProto(result));
            }

            responseObserver.onNext(response.build());
            responseObserver.onCompleted();

        } catch (Exception exception) {

            handleError(exception, responseObserver);
        }
    }

    private void handleError(
            Exception exception,
            StreamObserver<?> responseObserver) {

        Status status;

        if (exception instanceof InvalidRequestException) {

            status = Status.INVALID_ARGUMENT
                    .withDescription(exception.getMessage());

        } else if (exception instanceof ResourceNotFoundException) {

            status = Status.NOT_FOUND
                    .withDescription(exception.getMessage());

        } else if (exception instanceof ConflictException) {

            status = Status.ALREADY_EXISTS
                    .withDescription(exception.getMessage());

        } else if (exception instanceof DataIntegrityViolationException
                && isDuplicateVote(exception)) {

            status = Status.ALREADY_EXISTS
                    .withDescription(
                            "You have already voted in this voting session.");

        } else if (exception instanceof DataAccessResourceFailureException) {

            status = Status.UNAVAILABLE
                    .withDescription("Database is unavailable.");

        } else {

            log.error("Movie voting operation failed", exception);

            status = Status.INTERNAL
                    .withDescription("Movie voting operation failed.");
        }

        responseObserver.onError(status.asRuntimeException());
    }

    private boolean isDuplicateVote(Throwable exception) {

        while (exception != null) {

            if (exception.getMessage() != null
                    && exception.getMessage().contains(
                    "uq_movie_votes_session_email")) {

                return true;
            }

            exception = exception.getCause();
        }

        return false;
    }
}
