using Cinema.Grpc;
using CinemaApi.DTOs;
using CinemaApi.Helpers;
using CinemaApi.Services;
using CinemaApi.Validation;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;

namespace CinemaApi.Controllers;

[ApiController]
[Route("api/voting-sessions")]
public class VotingSessionsController : ControllerBase
{
    private readonly IMovieProposalService movieProposalService;
    private readonly ILogger<VotingSessionsController> logger;

    public VotingSessionsController(
        IMovieProposalService movieProposalService,
        ILogger<VotingSessionsController> logger)
    {
        this.movieProposalService = movieProposalService;
        this.logger = logger;
    }

    /// <summary>
    /// Publishes the three movie proposals of one screening and answers with
    /// the session that was actually stored, so the administrator sees the real
    /// screening data and the real proposals instead of a guess.
    /// </summary>
    [HttpPost]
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
}
