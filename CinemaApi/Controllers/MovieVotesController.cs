using Cinema.Grpc;
using CinemaApi.DTOs;
using CinemaApi.Helpers;
using CinemaApi.Services;
using CinemaApi.Validation;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;

namespace CinemaApi.Controllers;

/// <summary>
/// Handles movie voting operations.
/// GET    /api/movie-votes/proposals  Retrieves the currently open movie proposals.
/// POST   /api/movie-votes  Submits a vote for a movie proposal.
/// GET    /api/voting-sessions/{votingSessionId}/results  Retrieves the voting results for a specific voting session.
/// </summary>

[ApiController]
[Route("api/movie-votes")]
public class MovieVotesController : ControllerBase
{
    private readonly IMovieVoteService movieVoteService;
    private readonly ILogger<MovieVotesController> logger;

    public MovieVotesController(
        IMovieVoteService movieVoteService,
        ILogger<MovieVotesController> logger)
    {
        this.movieVoteService = movieVoteService;
        this.logger = logger;
    }
    
    [HttpGet("proposals")]
    public async Task<IActionResult> GetOpenMovieProposals(
        CancellationToken cancellationToken)
    {
        try
        {
            var request = new GetOpenMovieProposalsRequest();

            var response = await movieVoteService.GetOpenMovieProposalsAsync(
                request,
                cancellationToken);

            var proposals = response.Proposals.Select(proposal =>
                new VotingResultDto(
                    proposal.ProposalId,
                    proposal.VotingSessionId,
                    proposal.MovieId,
                    proposal.MovieTitle,
                    proposal.Description,
                    proposal.VoteCount));

            return Ok(proposals);
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "getting open movie proposals");
        }
    }
    
    [HttpPost]
    public async Task<IActionResult> SubmitVote(
        SubmitVoteRequestDto request,
        CancellationToken cancellationToken)
    {
        var errors = SubmitVoteRequestValidator.Validate(request);

        if (errors.Count > 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                string.Join(" ", errors));
        }

        try
        {
            var grpcRequest = new SubmitVoteRequest
            {
                MovieProposalId = request.MovieProposalId,
                StudentEmail = request.StudentEmail
            };

            var response = await movieVoteService.SubmitVoteAsync(
                grpcRequest,
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    response.Message);
            }

            var results = response.Results.Select(proposal =>
                new VotingResultDto(
                    proposal.ProposalId,
                    proposal.VotingSessionId,
                    proposal.MovieId,
                    proposal.MovieTitle,
                    proposal.Description,
                    proposal.VoteCount));

            return Ok(new
            {
                response.Message,
                Results = results
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "submitting a vote");
        }
    }
    
    [HttpGet("~/api/voting-sessions/{votingSessionId:long}/results")]
    public async Task<IActionResult> GetVotingResults(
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
            var request = new GetVotingResultsRequest
            {
                VotingSessionId = votingSessionId
            };

            var response = await movieVoteService.GetVotingResultsAsync(
                request,
                cancellationToken);

            var results = response.Results.Select(proposal =>
                new VotingResultDto(
                    proposal.ProposalId,
                    proposal.VotingSessionId,
                    proposal.MovieId,
                    proposal.MovieTitle,
                    proposal.Description,
                    proposal.VoteCount));

            return Ok(results);
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "getting voting results");
        }
    }
}