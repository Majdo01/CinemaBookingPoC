using Cinema.Grpc;

namespace CinemaApi.Services;

public interface IMovieProposalService
{
    Task<CreateMovieProposalResponse> CreateMovieProposalsAsync(
        CreateMovieProposalRequest request,
        CancellationToken cancellationToken = default);

    Task<CloseVotingSessionResponse> CloseVotingSessionAsync(
        CloseVotingSessionRequest request,
        CancellationToken cancellationToken = default);

    Task<RemoveMovieProposalResponse> RemoveMovieProposalAsync(
        RemoveMovieProposalRequest request,
        CancellationToken cancellationToken = default);
}
