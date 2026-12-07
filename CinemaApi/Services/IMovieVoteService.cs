using Cinema.Grpc;

namespace CinemaApi.Services;

public interface IMovieVoteService
{
    Task<GetOpenMovieProposalsResponse> GetOpenMovieProposalsAsync(
        GetOpenMovieProposalsRequest request,
        CancellationToken cancellationToken);

    Task<SubmitVoteResponse> SubmitVoteAsync(
        SubmitVoteRequest request,
        CancellationToken cancellationToken);

    Task<GetVotingResultsResponse> GetVotingResultsAsync(
        GetVotingResultsRequest request,
        CancellationToken cancellationToken);
}