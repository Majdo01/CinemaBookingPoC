using Cinema.Grpc;

namespace CinemaApi.Services;

/// <summary>
/// Reads every voting session together with its screening slot and the vote
/// counts of its proposals. Java owns this read model; the C# API only exposes
/// it over REST.
/// </summary>
public interface IVotingResultsService
{
    Task<GetAllVotingResultsResponse> GetAllVotingResultsAsync(
        CancellationToken cancellationToken = default);
}
