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

    public Func<CloseVotingSessionRequest, CancellationToken, Task<CloseVotingSessionResponse>>?
        CloseHandler { get; set; }

    public Func<RemoveMovieProposalRequest, CancellationToken, Task<RemoveMovieProposalResponse>>?
        RemoveHandler { get; set; }

    public Func<CreateScreeningFromWinnerRequest, CancellationToken, Task<CreateScreeningFromWinnerResponse>>?
        CreateScreeningHandler { get; set; }

    public int Calls { get; private set; }

    public int CloseCalls { get; private set; }

    public int RemoveCalls { get; private set; }

    public int CreateScreeningCalls { get; private set; }

    public CreateMovieProposalRequest? LastRequest { get; private set; }

    public CloseVotingSessionRequest? LastCloseRequest { get; private set; }

    public RemoveMovieProposalRequest? LastRemoveRequest { get; private set; }

    public CreateScreeningFromWinnerRequest? LastCreateScreeningRequest { get; private set; }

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

    public Task<CloseVotingSessionResponse> CloseVotingSessionAsync(
        CloseVotingSessionRequest request,
        CancellationToken cancellationToken)
    {
        CloseCalls++;
        LastCloseRequest = request;

        if (CloseHandler is null)
        {
            throw new InvalidOperationException("No close handler was configured.");
        }

        return CloseHandler(request, cancellationToken);
    }

    public Task<RemoveMovieProposalResponse> RemoveMovieProposalAsync(
        RemoveMovieProposalRequest request,
        CancellationToken cancellationToken)
    {
        RemoveCalls++;
        LastRemoveRequest = request;

        if (RemoveHandler is null)
        {
            throw new InvalidOperationException("No remove handler was configured.");
        }

        return RemoveHandler(request, cancellationToken);
    }

    public Task<CreateScreeningFromWinnerResponse> CreateScreeningFromWinnerAsync(
        CreateScreeningFromWinnerRequest request,
        CancellationToken cancellationToken)
    {
        CreateScreeningCalls++;
        LastCreateScreeningRequest = request;

        if (CreateScreeningHandler is null)
        {
            throw new InvalidOperationException("No create screening handler was configured.");
        }

        return CreateScreeningHandler(request, cancellationToken);
    }
}
