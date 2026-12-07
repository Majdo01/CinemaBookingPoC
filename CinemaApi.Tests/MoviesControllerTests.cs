using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

public class MoviesControllerTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static MoviesController CreateController(FakeMovieService service) =>
        new(service, NullLogger<MoviesController>.Instance);

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    private static RpcException RpcError(StatusCode statusCode, string detail) =>
        new(new Status(statusCode, detail));

    [Fact]
    public async Task GetMovies_ReturnsTheCatalogueOrderedByTitle()
    {
        var service = new FakeMovieService
        {
            Handler = _ => Task.FromResult(new MovieList
            {
                Movies =
                {
                    new Movie { Id = 1, Title = "Perfect Days" },
                    new Movie { Id = 2, Title = "Dune: Part Two" },
                    new Movie { Id = 3, Title = "Oppenheimer" }
                }
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetMovies(CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        var body = Assert.IsAssignableFrom<IEnumerable<object>>(ok.Value).ToList();
        Assert.Equal(3, body.Count);

        JsonElement first = Serialize(body[0]);
        Assert.Equal(2, first.GetProperty("id").GetInt64());
        Assert.Equal("Dune: Part Two", first.GetProperty("title").GetString());

        JsonElement last = Serialize(body[2]);
        Assert.Equal(1, last.GetProperty("id").GetInt64());
        Assert.Equal("Perfect Days", last.GetProperty("title").GetString());

        Assert.Equal(1, service.Calls);
    }

    [Fact]
    public async Task GetMovies_GrpcUnavailable_Returns503()
    {
        var service = new FakeMovieService
        {
            Handler = _ => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetMovies(CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Contains(
            "unavailable",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task GetMovies_GrpcInternalFailure_Returns502WithoutDetails()
    {
        var service = new FakeMovieService
        {
            Handler = _ => throw RpcError(
                StatusCode.Internal,
                "org.postgresql.util.PSQLException: connection refused")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetMovies(CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);

        string error = Serialize(badGateway.Value).GetProperty("error").GetString()!;
        Assert.DoesNotContain("PSQLException", error);
    }
}
