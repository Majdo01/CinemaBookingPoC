package dk.via.cinema.service;

import dk.via.cinema.entity.MovieProposalEntity;
import dk.via.cinema.entity.MovieVotingSessionEntity;
import dk.via.cinema.entity.ScreeningEntity;
import dk.via.cinema.exception.ConflictException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.exception.ResourceNotFoundException;
import dk.via.cinema.grpc.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class MovieProposalGrpcService
    extends MovieProposalServiceGrpc.MovieProposalServiceImplBase {

    private static final Logger log =
        LoggerFactory.getLogger(MovieProposalGrpcService.class);

    private static final String ALREADY_PUBLISHED_MESSAGE =
        "A voting session already exists for this screening.";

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
                        proposal.getMovieId(),
                        proposal.getDescription()));
            }

            MovieProposalService.PublishedProposals published =
                movieProposalService.createAndPublishProposals(
                    request.getScreeningId(),
                    proposals);

            MovieVotingSessionEntity votingSession =
                published.votingSession();

            CreateMovieProposalResponse response =
                CreateMovieProposalResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Movie proposals published successfully.")
                    .setVotingSessionId(votingSession.getId())
                    .setStatus(votingSession.getStatus())
                    .setVotingSession(toProto(published))
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (InvalidRequestException exception) {

            fail(responseObserver, Status.INVALID_ARGUMENT,
                exception.getMessage());

        } catch (ResourceNotFoundException exception) {

            fail(responseObserver, Status.NOT_FOUND,
                exception.getMessage());

        } catch (ConflictException exception) {

            fail(responseObserver, Status.ALREADY_EXISTS,
                exception.getMessage());

        } catch (DataIntegrityViolationException exception) {

            log.warn("Voting session rejected by a database constraint",
                exception);

            fail(responseObserver, Status.ALREADY_EXISTS,
                ALREADY_PUBLISHED_MESSAGE);

        } catch (DataAccessResourceFailureException exception) {

            log.error("Database unavailable", exception);

            fail(responseObserver, Status.UNAVAILABLE,
                "Database is unavailable.");

        } catch (Exception exception) {

            log.error("Creating movie proposals failed", exception);

            fail(responseObserver, Status.INTERNAL,
                "Movie proposals could not be published.");
        }
    }

    @Override
    public void closeVotingSession(
        CloseVotingSessionRequest request,
        StreamObserver<CloseVotingSessionResponse> responseObserver) {

        try {
            MovieVotingSessionEntity votingSession =
                movieProposalService.closeVotingSession(
                    request.getVotingSessionId());

            CloseVotingSessionResponse response =
                CloseVotingSessionResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Voting session closed successfully.")
                    .setVotingSessionId(votingSession.getId())
                    .setStatus(votingSession.getStatus())
                    .setVotingDeadline(
                        votingSession.getVotingDeadline().toString())
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (InvalidRequestException exception) {

            fail(responseObserver, Status.INVALID_ARGUMENT,
                exception.getMessage());

        } catch (ResourceNotFoundException exception) {

            fail(responseObserver, Status.NOT_FOUND,
                exception.getMessage());

        } catch (ConflictException exception) {

            fail(responseObserver, Status.FAILED_PRECONDITION,
                exception.getMessage());

        } catch (DataAccessResourceFailureException exception) {

            log.error("Database unavailable", exception);

            fail(responseObserver, Status.UNAVAILABLE,
                "Database is unavailable.");

        } catch (Exception exception) {

            log.error("Closing voting session failed", exception);

            fail(responseObserver, Status.INTERNAL,
                "Voting session could not be closed.");
        }
    }

    @Override
    public void removeMovieProposal(
        RemoveMovieProposalRequest request,
        StreamObserver<RemoveMovieProposalResponse> responseObserver) {

        try {
            MovieProposalEntity proposal =
                movieProposalService.removeMovieProposal(
                    request.getProposalId());

            RemoveMovieProposalResponse response =
                RemoveMovieProposalResponse.newBuilder()
                    .setSuccess(true)
                    .setMessage("Movie proposal removed successfully.")
                    .setProposalId(proposal.getId())
                    .setVotingSessionId(
                        proposal.getVotingSession().getId())
                    .setStatus(proposal.getStatus())
                    .build();

            responseObserver.onNext(response);
            responseObserver.onCompleted();

        } catch (InvalidRequestException exception) {

            fail(responseObserver, Status.INVALID_ARGUMENT,
                exception.getMessage());

        } catch (ResourceNotFoundException exception) {

            fail(responseObserver, Status.NOT_FOUND,
                exception.getMessage());

        } catch (ConflictException exception) {

            fail(responseObserver, Status.FAILED_PRECONDITION,
                exception.getMessage());

        } catch (DataAccessResourceFailureException exception) {

            log.error("Database unavailable", exception);

            fail(responseObserver, Status.UNAVAILABLE,
                "Database is unavailable.");

        } catch (Exception exception) {

            log.error("Removing movie proposal failed", exception);

            fail(responseObserver, Status.INTERNAL,
                "Movie proposal could not be removed.");
        }
    }

    private static PublishedVotingSession toProto(
        MovieProposalService.PublishedProposals published) {

        MovieVotingSessionEntity votingSession =
            published.votingSession();

        ScreeningEntity screening =
            votingSession.getScreening();

        PublishedVotingSession.Builder builder =
            PublishedVotingSession.newBuilder()
                .setVotingSessionId(votingSession.getId())
                .setScreeningId(screening.getId())
                .setStartTime(screening.getStartTime().toString())
                .setRoom(screening.getRoom())
                .setStatus(votingSession.getStatus())
                .setVotingDeadline(
                    votingSession.getVotingDeadline().toString());

        for (MovieProposalEntity proposal : published.proposals()) {

            Long movieId = proposal.getMovieId();

            builder.addProposals(
                PublishedMovieProposal.newBuilder()
                    .setProposalId(
                        proposal.getId() == null
                            ? 0L : proposal.getId())
                    .setPosition(proposal.getPosition())
                    .setMovieId(movieId == null ? 0L : movieId)
                    .setMovieTitle(proposal.getMovieTitle())
                    .setDescription(proposal.getDescription())
                    .setStatus(proposal.getStatus())
                    .build());
        }

        return builder.build();
    }

    private static void fail(
        StreamObserver<?> responseObserver,
        Status status,
        String description) {

        responseObserver.onError(
            status.withDescription(description)
                .asRuntimeException());
    }
}