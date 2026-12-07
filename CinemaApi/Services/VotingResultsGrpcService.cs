using Cinema.Grpc;

namespace CinemaApi.Services;

public class VotingResultsGrpcService : IVotingResultsService
{
    private static readonly TimeSpan CallTimeout = TimeSpan.FromSeconds(10);

    private readonly VotingResultsService.VotingResultsServiceClient client;

    public VotingResultsGrpcService(
        VotingResultsService.VotingResultsServiceClient client)
    {
        this.client = client;
    }

    public async Task<GetAllVotingResultsResponse> GetAllVotingResultsAsync(
        CancellationToken cancellationToken = default)
    {
        return await client
            .GetAllVotingResultsAsync(
                new GetAllVotingResultsRequest(),
                deadline: DateTime.UtcNow.Add(CallTimeout),
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }
}
