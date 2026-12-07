using Cinema.Grpc;
using CinemaApi.Services;

namespace CinemaApi.Tests;

/// <summary>
/// Stand-in for the gRPC client: lets each test decide what the Java service
/// returns or throws, so no running gRPC server is required.
/// </summary>
internal sealed class FakeMovieProposalService : IMovieProposalService
{
    public Func<CreateMovieProposalRequest, CancellationToken, Task<CreateMovieProposalResponse>>?
        Handler { get; set; }

    public int Calls { get; private set; }

    public CreateMovieProposalRequest? LastRequest { get; private set; }

    public Task<CreateMovieProposalResponse> CreateMovieProposalsAsync(
        CreateMovieProposalRequest request,
        CancellationToken cancellationToken)
    {
        Calls++;
        LastRequest = request;

        if (Handler is null)
        {
            throw new InvalidOperationException("No handler was configured.");
        }

        return Handler(request, cancellationToken);
    }
}
