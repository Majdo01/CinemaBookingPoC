using Cinema.Grpc;

namespace CinemaApi.Services;

public class MovieVoteGrpcService : IMovieVoteService
{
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

    private static DateTime CallDeadline =>
        DateTime.UtcNow.Add(CallTimeout);
}