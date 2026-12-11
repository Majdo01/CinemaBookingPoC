using Cinema.Grpc;
using CinemaApi.DTOs;
using CinemaApi.Helpers;
using CinemaApi.Services;
using CinemaApi.Validation;
using Grpc.Core;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace CinemaApi.Controllers;

[ApiController]
[Route("api/voting-sessions")]
public class VotingSessionsController : ControllerBase
{
    private readonly IMovieProposalService movieProposalService;
    private readonly IMovieVoteService movieVoteService;
    private readonly IVotingResultsService votingResultsService;
    private readonly ILogger<VotingSessionsController> logger;

    public VotingSessionsController(
        IMovieProposalService movieProposalService,
        IMovieVoteService movieVoteService,
        IVotingResultsService votingResultsService,
        ILogger<VotingSessionsController> logger)
    {
        this.movieProposalService = movieProposalService;
        this.movieVoteService = movieVoteService;
        this.votingResultsService = votingResultsService;
        this.logger = logger;
    }

    /// <summary>
    /// Returns every voting session with its screening slot, its status and its
    /// proposals with their vote counts. The proposal id is answered as "id"
    /// because that is the property the Blazor voting and results pages read.
    /// An empty collection is a valid answer when nothing has been published.
    /// </summary>
    [HttpGet]
    public async Task<IActionResult> GetVotingSessions(
        CancellationToken cancellationToken)
    {
        try
        {
            var response = await votingResultsService
                .GetAllVotingResultsAsync(cancellationToken);

            return Ok(response.Sessions.Select(session => new
            {
                id = session.VotingSessionId,
                screeningId = session.ScreeningId,
                startTime = session.StartTime,
                room = session.Room,
                status = session.Status,
                votingDeadline = session.VotingDeadline,
                proposals = session.Proposals.Select(proposal => new
                {
                    id = proposal.ProposalId,
                    movieId = proposal.MovieId,
                    movieTitle = proposal.MovieTitle,
                    description = proposal.Description,
                    voteCount = proposal.VoteCount,
                    status = proposal.Status
                })
            }));
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "getting the voting sessions");
        }
    }

    /// <summary>
    /// Records one student's vote in the voting session named by the URL. The
    /// URL is authoritative: a proposal that belongs to another voting session
    /// is rejected, so a student cannot vote in a slot they did not open.
    /// </summary>
    [HttpPost("{votingSessionId:long}/votes")]
    public async Task<IActionResult> SubmitVote(
        long votingSessionId,
        [FromBody] SubmitVoteRequestDto? request,
        CancellationToken cancellationToken)
    {
        if (votingSessionId <= 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "Voting session ID must be greater than 0.");
        }

        if (request is null)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "The request body is required.");
        }

        IReadOnlyList<string> validationErrors =
            SubmitVoteRequestValidator.Validate(request);

        if (validationErrors.Count > 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                string.Join(" ", validationErrors));
        }

        try
        {
            // The session in the URL must own the proposal. Reading the stored
            // proposals also proves that the session exists, so an unknown
            // session is answered with 404 by the gRPC NotFound mapping.
            var sessionResults = await movieVoteService.GetVotingResultsAsync(
                new GetVotingResultsRequest
                {
                    VotingSessionId = votingSessionId
                },
                cancellationToken);

            if (!sessionResults.Results
                    .Any(proposal => proposal.ProposalId == request.MovieProposalId))
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    "The selected movie proposal does not belong to this voting session.");
            }

            var response = await movieVoteService.SubmitVoteAsync(
                new SubmitVoteRequest
                {
                    MovieProposalId = request.MovieProposalId,
                    StudentEmail = request.StudentEmail
                },
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    string.IsNullOrWhiteSpace(response.Message)
                        ? "The vote could not be recorded."
                        : response.Message);
            }

            return Ok(new
            {
                response.Message,
                results = response.Results.Select(ToDto)
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception,
                logger,
                $"submitting a vote for voting session {votingSessionId}");
        }
    }

    /// <summary>
    /// Publishes the three movie proposals of one screening and answers with
    /// the session that was actually stored, so the administrator sees the real
    /// screening data and the real proposals instead of a guess.
    /// Publishing movie proposals is an administrator operation.
    /// </summary>
    [HttpPost]
    [Authorize(Roles = AdminRoles.Admin)]
    public async Task<IActionResult> CreateVotingSession(
        [FromBody] CreateVotingSessionRequestDto? request,
        CancellationToken cancellationToken)
    {
        IReadOnlyList<string> validationErrors =
            CreateVotingSessionRequestValidator.Validate(request);

        if (validationErrors.Count > 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                string.Join(" ", validationErrors));
        }

        try
        {
            var grpcRequest = new CreateMovieProposalRequest
            {
                ScreeningId = request!.ScreeningId
            };

            grpcRequest.Proposals.AddRange(
                request.Proposals!.Select(proposal =>
                    new Cinema.Grpc.MovieProposal
                    {
                        MovieId = proposal!.MovieId,
                        Description = proposal.Description!.Trim()
                    }));

            var response = await movieProposalService.CreateMovieProposalsAsync(
                grpcRequest,
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    string.IsNullOrWhiteSpace(response.Message)
                        ? "The movie proposals could not be published."
                        : response.Message);
            }

            PublishedVotingSession? session = response.VotingSession;

            if (session is null)
            {
                // The publication may have happened, but answering 200 with an
                // invented session would tell the administrator something that
                // was never read back from the database.
                return GrpcErrorHandler.Error(
                    StatusCodes.Status502BadGateway,
                    "The Cinema application server did not return the published voting session.");
            }

            return Ok(new
            {
                id = session.VotingSessionId,
                screeningId = session.ScreeningId,
                startTime = session.StartTime,
                room = session.Room,
                status = session.Status,
                proposals = session.Proposals
                    .OrderBy(proposal => proposal.Position)
                    .Select(proposal => new
                    {
                        id = proposal.ProposalId,
                        movieId = proposal.MovieId,
                        movieTitle = proposal.MovieTitle,
                        description = proposal.Description
                    })
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "creating movie proposals");
        }
    }
    
    /// <summary>
    /// Closes an existing voting session.
    /// </summary>
    [HttpPost("{votingSessionId:long}/close")]
    [Authorize(Roles = AdminRoles.Admin)]
    public async Task<IActionResult> CloseVotingSession(
        long votingSessionId,
        CancellationToken cancellationToken)
    {
        if (votingSessionId <= 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "Voting session ID must be greater than 0.");
        }

        try
        {
            var response = await movieProposalService.CloseVotingSessionAsync(
                new CloseVotingSessionRequest
                {
                    VotingSessionId = votingSessionId
                },
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    string.IsNullOrWhiteSpace(response.Message)
                        ? "The voting session could not be closed."
                        : response.Message);
            }

            return Ok(new
            {
                response.VotingSessionId,
                response.Status,
                response.VotingDeadline,
                response.Message
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "closing a voting session");
        }
    }
    
    [HttpDelete("~/api/movie-proposals/{proposalId:long}")]
    [Authorize(Roles = AdminRoles.Admin)]
    public async Task<IActionResult> RemoveMovieProposal(
        long proposalId,
        CancellationToken cancellationToken)
    {
        if (proposalId <= 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "Proposal ID must be greater than 0.");
        }

        try
        {
            var response = await movieProposalService.RemoveMovieProposalAsync(
                new RemoveMovieProposalRequest
                {
                    ProposalId = proposalId
                },
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    string.IsNullOrWhiteSpace(response.Message)
                        ? "The movie proposal could not be removed."
                        : response.Message);
            }

            return NoContent();
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "removing a movie proposal");
        }
    }

    /// <summary>Closing a voting session is an administrator operation.</summary>
    [HttpPost("{votingSessionId:long}/close")]
    [Authorize(Roles = AdminRoles.Admin)]
    public async Task<IActionResult> CloseVotingSession(
        long votingSessionId,
        CancellationToken cancellationToken)
    {
        if (votingSessionId <= 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "Voting session ID must be greater than 0.");
        }

        try
        {
            var response = await movieProposalService.CloseVotingSessionAsync(
                new CloseVotingSessionRequest
                {
                    VotingSessionId = votingSessionId
                },
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    string.IsNullOrWhiteSpace(response.Message)
                        ? "The voting session could not be closed."
                        : response.Message);
            }

            return Ok(new
            {
                id = response.VotingSessionId,
                status = response.Status,
                votingDeadline = response.VotingDeadline
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "closing a voting session");
        }
    }

    private static VotingResultDto ToDto(VotingResult proposal) =>
        new(
            proposal.ProposalId,
            proposal.VotingSessionId,
            proposal.MovieId,
            proposal.MovieTitle,
            proposal.Description,
            proposal.VoteCount);
}
