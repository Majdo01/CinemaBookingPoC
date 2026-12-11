using Cinema.Grpc;

namespace CinemaApi.Services;

public class MovieProposalGrpcService : IMovieProposalService
{
    private static readonly TimeSpan CallTimeout = TimeSpan.FromSeconds(10);

    private readonly MovieProposalService.MovieProposalServiceClient client;

    public MovieProposalGrpcService(
        MovieProposalService.MovieProposalServiceClient client)
    {
        this.client = client;
    }

    public async Task<CreateMovieProposalResponse> CreateMovieProposalsAsync(
        CreateMovieProposalRequest request,
        CancellationToken cancellationToken = default)
    {
        return await client
            .CreateMovieProposalsAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }
    
    public async Task<CloseVotingSessionResponse> CloseVotingSessionAsync(
        CloseVotingSessionRequest request,
        CancellationToken cancellationToken = default)
    {
        return await client
            .CloseVotingSessionAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }

    public async Task<RemoveMovieProposalResponse> RemoveMovieProposalAsync(
        RemoveMovieProposalRequest request,
        CancellationToken cancellationToken = default)
    {
        return await client
            .RemoveMovieProposalAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }

    public async Task<CloseVotingSessionResponse> CloseVotingSessionAsync(
        CloseVotingSessionRequest request,
        CancellationToken cancellationToken = default)
    {
        return await client
            .CloseVotingSessionAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }

    public async Task<RemoveMovieProposalResponse> RemoveMovieProposalAsync(
        RemoveMovieProposalRequest request,
        CancellationToken cancellationToken = default)
    {
        return await client
            .RemoveMovieProposalAsync(
                request,
                deadline: CallDeadline,
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }

    private static DateTime CallDeadline => DateTime.UtcNow.Add(CallTimeout);
}
