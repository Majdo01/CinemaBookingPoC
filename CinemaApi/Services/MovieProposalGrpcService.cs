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

    private static DateTime CallDeadline => DateTime.UtcNow.Add(CallTimeout);
}