using Cinema.Grpc;
using CinemaApi.Services;

namespace CinemaApi.Tests;

internal sealed class FakeVotingResultsService : IVotingResultsService
{
    public Func<CancellationToken, Task<GetAllVotingResultsResponse>>? Handler
        { get; set; }

    public int Calls { get; private set; }

    public Task<GetAllVotingResultsResponse> GetAllVotingResultsAsync(
        CancellationToken cancellationToken = default)
    {
        Calls++;

        if (Handler is null)
        {
            throw new InvalidOperationException("No handler was configured.");
        }

        return Handler(cancellationToken);
    }
}
