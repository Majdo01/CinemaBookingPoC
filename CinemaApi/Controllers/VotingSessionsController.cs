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

    [HttpPost]
    public async Task<IActionResult> CreateVotingSession(
        [FromBody] CreateVotingSessionRequestDto request,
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
                ScreeningId = request.ScreeningId
            };

            grpcRequest.Proposals.AddRange(
                request.Proposals.Select(proposal =>
                    new Cinema.Grpc.MovieProposal
                    {
                        MovieTitle = proposal.MovieTitle.Trim(),
                        Description = proposal.Description.Trim()
                    }));

            var response = await movieProposalService.CreateMovieProposalsAsync(
                grpcRequest,
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    response.Message);
            }

            return Ok(new
            {
                response.VotingSessionId,
                response.Status,
                response.Message
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "creating movie proposals");
        }
    }
}