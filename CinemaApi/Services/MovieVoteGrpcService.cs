using Cinema.Grpc;

namespace CinemaApi.Services;

public class MovieVoteGrpcService : IMovieVoteService
{
    //This defines how long the application is willing to wait for a gRPC operation.
    private static readonly TimeSpan CallTimeout = TimeSpan.FromSeconds(10);

    private readonly MovieVoteService.MovieVoteServiceClient client;

    public MovieVoteGrpcService(
        MovieVoteService.MovieVoteServiceClient client)
    {
        this.client = client;
    }

    public async Task<GetOpenMovieProposalsResponse> GetOpenMovieProposalsAsync(
        GetOpenMovieProposalsRequest request,
        CancellationToken cancellationToken)
    {
        return await client
            .GetOpenMovieProposalsAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }

    public async Task<SubmitVoteResponse> SubmitVoteAsync(
        SubmitVoteRequest request,
        CancellationToken cancellationToken)
    {
        return await client
            .SubmitVoteAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }

    public async Task<GetVotingResultsResponse> GetVotingResultsAsync(
        GetVotingResultsRequest request,
        CancellationToken cancellationToken)
    {
        return await client
            .GetVotingResultsAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }

    //This calculates the exact time when the gRPC call should stop waiting.
    private static DateTime CallDeadline =>
        DateTime.UtcNow.Add(CallTimeout);
}