using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using CinemaApi.DTOs;
using CinemaApi.Validation;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

public class ScreeningsControllerTests
{
    private static readonly DateTime ValidStartTime =
        new(2026, 12, 5, 21, 0, 0, DateTimeKind.Unspecified);

    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static ScreeningsController CreateController(FakeScreeningService service) =>
        new(service, NullLogger<ScreeningsController>.Instance);

    private static CreateScreeningRequestDto ValidRequest() =>
        new(7, "2026-12-05T21:00:00", CreateScreeningRequestValidator.AuditoriumName);

    private static RpcException RpcError(StatusCode statusCode, string detail) =>
        new(new Status(statusCode, detail));

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    private static FakeScreeningService SuccessfulCreateService() =>
        new()
        {
            CreateHandler = (request, _) => Task.FromResult(new CreateScreeningResponse
            {
                Success = true,
                Message = "Screening created successfully.",
                Screening = new Screening
                {
                    Id = 42,
                    MovieId = request.MovieId,
                    MovieTitle = "Perfect Days",
                    StartTime = request.StartTime,
                    Room = "Auditorium 2"
                }
            })
        };

    [Fact]
    public async Task CreateScreening_ValidRequest_Returns201WithCreatedScreening()
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            ValidRequest(),
            CancellationToken.None);

        var created = Assert.IsType<CreatedResult>(result);
        Assert.Equal(201, created.StatusCode);
        Assert.Equal("/api/screenings", created.Location);

        JsonElement body = Serialize(created.Value);
        Assert.Equal(42, body.GetProperty("id").GetInt64());
        Assert.Equal(7, body.GetProperty("movieId").GetInt64());
        Assert.Equal("Perfect Days", body.GetProperty("movieTitle").GetString());
        Assert.Equal("2026-12-05T21:00:00", body.GetProperty("startTime").GetString());
        Assert.Equal("Auditorium 2", body.GetProperty("room").GetString());

        Assert.Equal(1, service.CreateCalls);
        Assert.Equal(7, service.LastCreateRequest!.MovieId);
        Assert.Equal(
            CreateScreeningRequestValidator.AuditoriumName,
            service.LastCreateRequest.Room);
        Assert.Equal(ValidStartTime, DateTime.Parse(service.LastCreateRequest.StartTime));
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-3)]
    public async Task CreateScreening_InvalidMovieId_Returns400(long movieId)
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            new CreateScreeningRequestDto(
                movieId, "2026-12-05T21:00:00", "Auditorium 2"),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "movieId",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.CreateCalls);
    }

    [Theory]
    [InlineData("Sal 1")]
    [InlineData("Sal 2")]
    [InlineData("Sal 3")]
    [InlineData("Auditorium 1")]
    public async Task CreateScreening_AnotherRoom_Returns400(string room)
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            new CreateScreeningRequestDto(7, "2026-12-05T21:00:00", room),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);

        string error = Serialize(badRequest.Value).GetProperty("error").GetString()!;
        Assert.Contains("room", error);
        Assert.Contains("Auditorium 2", error);
        Assert.Equal(0, service.CreateCalls);
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    [InlineData("   ")]
    public async Task CreateScreening_WithoutARoom_LetsTheServerAssignAuditorium2(
        string? room)
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            new CreateScreeningRequestDto(7, "2026-12-05T21:00:00", room),
            CancellationToken.None);

        Assert.IsType<CreatedResult>(result);
        Assert.Equal(1, service.CreateCalls);
        Assert.Equal(string.Empty, service.LastCreateRequest!.Room);
    }

    [Fact]
    public async Task CreateScreening_MissingRequiredFields_Returns400()
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            new CreateScreeningRequestDto(0, null!, null),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);

        string error = Serialize(badRequest.Value).GetProperty("error").GetString()!;
        Assert.Contains("movieId", error);
        Assert.Contains("startTime", error);
        Assert.Equal(0, service.CreateCalls);
    }

    [Theory]
    [InlineData("tomorrow evening")]
    [InlineData("2026-13-45T99:00:00")]
    [InlineData("2026-12-05 21:00:00")]
    [InlineData("2026-12-05T21:00:00Z")]
    [InlineData("")]
    public async Task CreateScreening_MalformedStartTime_Returns400(string startTime)
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            new CreateScreeningRequestDto(7, startTime, "Auditorium 2"),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "startTime",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.CreateCalls);
    }

    [Fact]
    public async Task CreateScreening_GrpcInvalidArgument_Returns400WithServerMessage()
    {
        var service = new FakeScreeningService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.InvalidArgument,
                "Movie with id 99 does not exist in the catalogue.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Movie with id 99 does not exist in the catalogue.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreening_PastStartTime_Returns400WithServerMessage()
    {
        var service = new FakeScreeningService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.InvalidArgument,
                "Screening must be in the future.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Screening must be in the future.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreening_TakenSlot_Returns409WithServerMessage()
    {
        var service = new FakeScreeningService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "The selected time is already booked.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "The selected time is already booked.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreening_GrpcUnavailable_Returns503()
    {
        var service = new FakeScreeningService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Contains(
            "unavailable",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreening_GrpcUnimplemented_Returns501()
    {
        var service = new FakeScreeningService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.Unimplemented,
                "Method not implemented.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult notImplemented = Assert.IsType<ObjectResult>(result);
        Assert.Equal(501, notImplemented.StatusCode);
    }

    [Fact]
    public async Task CreateScreening_GrpcUnexpectedFailure_Returns502WithoutDetails()
    {
        var service = new FakeScreeningService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.Internal,
                "java.lang.IllegalStateException: connection pool exhausted")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreening(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);

        string error = Serialize(badGateway.Value).GetProperty("error").GetString()!;
        Assert.DoesNotContain("IllegalStateException", error);
    }

    [Fact]
    public async Task GetScreenings_ReturnsAllScreenings()
    {
        var service = new FakeScreeningService
        {
            GetHandler = _ => Task.FromResult(new ScreeningList
            {
                Screenings =
                {
                    new Screening
                    {
                        Id = 1,
                        MovieId = 1,
                        MovieTitle = "Dune: Part Two",
                        StartTime = "2026-01-10T18:00",
                        Room = "Auditorium 2"
                    },
                    new Screening
                    {
                        Id = 2,
                        MovieId = 2,
                        MovieTitle = "Oppenheimer",
                        StartTime = "2026-01-10T21:00",
                        Room = "Auditorium 2"
                    }
                }
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetScreenings(CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        var body = Assert.IsAssignableFrom<IEnumerable<object>>(ok.Value).ToList();
        Assert.Equal(2, body.Count);

        JsonElement first = Serialize(body[0]);
        Assert.Equal(1, first.GetProperty("id").GetInt64());
        Assert.Equal(1, first.GetProperty("movieId").GetInt64());
        Assert.Equal("Dune: Part Two", first.GetProperty("movieTitle").GetString());
        Assert.Equal("Auditorium 2", first.GetProperty("room").GetString());
    }

    [Fact]
    public async Task GetScreenings_GrpcUnavailable_Returns503()
    {
        var service = new FakeScreeningService
        {
            GetHandler = _ => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetScreenings(CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Equal(
            "The Cinema application server is unavailable. Please try again later.",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task GetScreenings_GrpcUnexpectedFailure_Returns502()
    {
        var service = new FakeScreeningService
        {
            GetHandler = _ => throw RpcError(
                StatusCode.Internal,
                "org.hibernate.exception.SQLGrammarException: could not extract ResultSet")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetScreenings(CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);

        string error = Serialize(badGateway.Value).GetProperty("error").GetString()!;
        Assert.DoesNotContain("SQLGrammarException", error);
    }

    [Fact]
    public async Task GetScreenings_GrpcInvalidArgument_Returns400()
    {
        var service = new FakeScreeningService
        {
            GetHandler = _ => throw RpcError(
                StatusCode.InvalidArgument,
                "Empty request not accepted.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetScreenings(CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
    }
}
