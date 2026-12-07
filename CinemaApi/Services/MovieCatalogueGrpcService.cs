using Cinema.Grpc;

namespace CinemaApi.Services;

/// <summary>
/// Thin wrapper around the generated gRPC client for the movie catalogue.
/// </summary>
public class MovieCatalogueGrpcService : IMovieService
{
    private static readonly TimeSpan CallTimeout = TimeSpan.FromSeconds(10);

    private readonly MovieCatalogueService.MovieCatalogueServiceClient client;

    public MovieCatalogueGrpcService(
        MovieCatalogueService.MovieCatalogueServiceClient client)
    {
        this.client = client;
    }

    public async Task<MovieList> GetMoviesAsync(
        CancellationToken cancellationToken = default)
    {
        return await client
            .ListMoviesAsync(
                new EmptyRequest(),
                deadline: DateTime.UtcNow.Add(CallTimeout),
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }
}
