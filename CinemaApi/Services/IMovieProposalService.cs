using Cinema.Grpc;

namespace CinemaApi.Services;

public interface IMovieProposalService
{
    Task<CreateMovieProposalResponse> CreateMovieProposalsAsync(
        CreateMovieProposalRequest request,
        CancellationToken cancellationToken);
}