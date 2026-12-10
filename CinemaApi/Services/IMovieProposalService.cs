using Cinema.Grpc;

namespace CinemaApi.Services;

public interface IMovieProposalService
{
    Task<CreateMovieProposalResponse> CreateMovieProposalsAsync(
        CreateMovieProposalRequest request,
        CancellationToken cancellationToken);
    
    Task<CloseVotingSessionResponse> CloseVotingSessionAsync(
        CloseVotingSessionRequest request,
        CancellationToken cancellationToken);

    Task<RemoveMovieProposalResponse> RemoveMovieProposalAsync(
        RemoveMovieProposalRequest request,
        CancellationToken cancellationToken);
}