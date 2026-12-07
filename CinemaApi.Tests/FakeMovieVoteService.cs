using Cinema.Grpc;
using CinemaApi.Services;

namespace CinemaApi.Tests;

internal sealed class FakeMovieVoteService : IMovieVoteService
{
    public Func<GetOpenMovieProposalsRequest, CancellationToken, Task<GetOpenMovieProposalsResponse>>?
        OpenHandler { get; set; }

    public Func<GetVotingResultsRequest, CancellationToken, Task<GetVotingResultsResponse>>?
        ResultsHandler { get; set; }

    public Func<SubmitVoteRequest, CancellationToken, Task<SubmitVoteResponse>>?
        SubmitHandler { get; set; }

    public int OpenCalls { get; private set; }

    public int ResultsCalls { get; private set; }

    public int SubmitCalls { get; private set; }

    public GetVotingResultsRequest? LastResultsRequest { get; private set; }

    public SubmitVoteRequest? LastSubmitRequest { get; private set; }

    public Task<GetOpenMovieProposalsResponse> GetOpenMovieProposalsAsync(
        GetOpenMovieProposalsRequest request,
        CancellationToken cancellationToken)
    {
        OpenCalls++;

        if (OpenHandler is null)
        {
            throw new InvalidOperationException("No open proposals handler was configured.");
        }

        return OpenHandler(request, cancellationToken);
    }

    public Task<GetVotingResultsResponse> GetVotingResultsAsync(
        GetVotingResultsRequest request,
        CancellationToken cancellationToken)
    {
        ResultsCalls++;
        LastResultsRequest = request;

        if (ResultsHandler is not null)
        {
            return ResultsHandler(request, cancellationToken);
        }

        // The session used by most tests contains proposal 100.
        return Task.FromResult(new GetVotingResultsResponse
        {
            Results =
            {
                new VotingResult
                {
                    ProposalId = 100,
                    VotingSessionId = request.VotingSessionId,
                    MovieId = 1,
                    MovieTitle = "Dune: Part Two",
                    Description = "Paul and the Fremen.",
                    VoteCount = 0
                }
            }
        });
    }

    public Task<SubmitVoteResponse> SubmitVoteAsync(
        SubmitVoteRequest request,
        CancellationToken cancellationToken)
    {
        SubmitCalls++;
        LastSubmitRequest = request;

        if (SubmitHandler is not null)
        {
            return SubmitHandler(request, cancellationToken);
        }

        return Task.FromResult(new SubmitVoteResponse
        {
            Success = true,
            Message = "Vote submitted successfully."
        });
    }
}
