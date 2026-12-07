using CinemaApi.Helpers;
using CinemaApi.Services;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;

namespace CinemaApi.Controllers;

/// <summary>
/// The movie catalogue. This is the only source of movies for the screening
/// form and the movie proposal form, so both flows select the same records.
/// </summary>
[ApiController]
[Route("api/[controller]")]
public class MoviesController : ControllerBase
{
    private readonly IMovieService movieService;
    private readonly ILogger<MoviesController> logger;

    public MoviesController(
        IMovieService movieService,
        ILogger<MoviesController> logger)
    {
        this.movieService = movieService;
        this.logger = logger;
    }

    [HttpGet]
    public async Task<IActionResult> GetMovies(CancellationToken cancellationToken)
    {
        try
        {
            var response = await movieService.GetMoviesAsync(cancellationToken);

            var movies = response.Movies
                .OrderBy(movie => movie.Title)
                .Select(movie => new
                {
                    movie.Id,
                    movie.Title
                });

            return Ok(movies);
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "listing the movie catalogue");
        }
    }
}
