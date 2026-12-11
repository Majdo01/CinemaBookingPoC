using Cinema.Grpc;
using CinemaApi.Helpers;
using CinemaApi.Services;
using Grpc.Core;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace CinemaApi.Controllers;

/// <summary>Removing a movie proposal is an administrator operation.</summary>
[ApiController]
[Route("api/movie-proposals")]
public class MovieProposalsController : ControllerBase
{
    private readonly IMovieProposalService movieProposalService;
    private readonly ILogger<MovieProposalsController> logger;

    public MovieProposalsController(
        IMovieProposalService movieProposalService,
        ILogger<MovieProposalsController> logger)
    {
        this.movieProposalService = movieProposalService;
        this.logger = logger;
    }

    [HttpDelete("{proposalId:long}")]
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

            return Ok(new
            {
                id = response.ProposalId,
                votingSessionId = response.VotingSessionId,
                status = response.Status
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "removing a movie proposal");
        }
    }
}
