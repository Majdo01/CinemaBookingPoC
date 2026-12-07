using Cinema.Grpc;

namespace CinemaApi.Services;

public interface IMovieService
{
    Task<MovieList> GetMoviesAsync(CancellationToken cancellationToken = default);
}
