using Cinema.Grpc;
using CinemaApi.Services;

namespace CinemaApi.Tests;

/// <summary>
/// Stand-in for the gRPC catalogue client, so the controller tests need no
/// running Java server.
/// </summary>
internal sealed class FakeMovieService : IMovieService
{
    public Func<CancellationToken, Task<MovieList>>? Handler { get; set; }

    public int Calls { get; private set; }

    public Task<MovieList> GetMoviesAsync(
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
