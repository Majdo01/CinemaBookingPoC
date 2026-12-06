package dk.via.cinema.service;

import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.grpc.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class MovieProposalGrpcService extends MovieProposalServiceGrpc.MovieProposalServiceImplBase {

    private static final Logger log =
            LoggerFactory.getLogger(MovieProposalGrpcService.class);

    private final MovieProposalService movieProposalService;

    public MovieProposalGrpcService(
            MovieProposalService movieProposalService) {

        this.movieProposalService = movieProposalService;
    }


    @Override
    public void createMovieProposals(
            CreateMovieProposalRequest request,
            StreamObserver<CreateMovieProposalResponse> responseObserver) {

        try {
            List<MovieProposalService.MovieProposalInput> proposals =
                    new ArrayList<>();

            for (MovieProposal proposal : request.getProposalsList()) {

                proposals.add(
                        new MovieProposalService.MovieProposalInput(
                                proposal.getMovieTitle(),
                                proposal.getDescription()));
            }

            MovieVotingSessionEntity votingSession =
                    movieProposalService.createAndPublishProposals(
                            request.getScreeningId(),
                            proposals);

            CreateMovieProposalResponse response =
                    CreateMovieProposalResponse.newBuilder()
                            .setSuccess(true)
                            .setMessage("Movie proposals published successfully.")
                            .setVotingSessionId(votingSession.getId())
                            .setStatus(votingSession.getStatus())
                            .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (InvalidRequestException exception) {

            responseObserver.onError(
                    Status.INVALID_ARGUMENT
                            .withDescription(exception.getMessage())
                            .asRuntimeException());

        } catch (DataAccessResourceFailureException exception) {

            log.error("Database unavailable", exception);

            responseObserver.onError(
                    Status.UNAVAILABLE
                            .withDescription("Database is unavailable.")
                            .asRuntimeException());

        } catch (Exception exception) {

            log.error("Creating movie proposals failed", exception);

            responseObserver.onError(
                    Status.INTERNAL
                            .withDescription("Movie proposals could not be published.")
                            .asRuntimeException());
        }
    }
}
