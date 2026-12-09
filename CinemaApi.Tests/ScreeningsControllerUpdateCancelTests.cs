using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using CinemaApi.DTOs;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

/// <summary>
/// PUT api/screenings/{id} and DELETE api/screenings/{id}. The controller tests
/// use the fake gRPC service, so the rules the Java service applies are
/// simulated by the gRPC status the fake throws: NOT_FOUND means the screening
/// does not exist, FAILED_PRECONDITION means the current state forbids the
/// change (started, reserved, slot taken).
/// </summary>
public class ScreeningsControllerUpdateCancelTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static ScreeningsController CreateController(FakeScreeningService service) =>
        new(service, NullLogger<ScreeningsController>.Instance);

    private static RpcException RpcError(StatusCode statusCode, string detail) =>
        new(new Status(statusCode, detail));

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    private static UpdateScreeningRequestDto ValidUpdate() =>
        new(2, "2030-06-15T21:00:00");

    private static FakeScreeningService SuccessfulUpdateService(string startTime) =>
        new()
        {
            UpdateHandler = (request, _) => Task.FromResult(new UpdateScreeningResponse
            {
                Success = true,
                Message = "Screening updated successfully.",
                Screening = new Screening
                {
                    Id = request.ScreeningId,
                    MovieId = request.MovieId,
                    MovieTitle = "Oppenheimer",
                    StartTime = request.StartTime,
                    Room = "Auditorium 2"
                }
            })
        };

    // --- Update --------------------------------------------------------------

    [Fact]
    public async Task UpdateScreening_ValidRequest_Returns200WithUpdatedScreening()
    {
        var service = SuccessfulUpdateService("2030-06-15T21:00:00");
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            42,
            new UpdateScreeningRequestDto(2, "2030-06-15T21:00:00"),
            CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, ok.StatusCode);

        JsonElement body = Serialize(ok.Value);
        Assert.Equal(42, body.GetProperty("id").GetInt64());
        Assert.Equal(2, body.GetProperty("movieId").GetInt64());
        Assert.Equal("Oppenheimer", body.GetProperty("movieTitle").GetString());
        Assert.Equal("2030-06-15T21:00:00", body.GetProperty("startTime").GetString());
        Assert.Equal("Auditorium 2", body.GetProperty("room").GetString());

        Assert.Equal(1, service.UpdateCalls);
        Assert.Equal(42, service.LastUpdateRequest!.ScreeningId);
        Assert.Equal(2, service.LastUpdateRequest.MovieId);
        // The value that passed validation is the value sent over gRPC.
        Assert.Equal("2030-06-15T21:00:00", service.LastUpdateRequest.StartTime);
    }

    [Fact]
    public async Task UpdateScreening_UnknownScreening_Returns404()
    {
        var service = new FakeScreeningService
        {
            UpdateHandler = (_, _) => throw RpcError(
                StatusCode.NotFound,
                "Screening not found.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            999,
            ValidUpdate(),
            CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Screening not found.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task UpdateScreening_TakenSlot_Returns409WithServerMessage()
    {
        var service = new FakeScreeningService
        {
            UpdateHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "The selected time is already booked.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            42,
            ValidUpdate(),
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "The selected time is already booked.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task UpdateScreening_ScreeningWithReservations_Returns409()
    {
        var service = new FakeScreeningService
        {
            UpdateHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "Screening has existing reservations.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            42,
            ValidUpdate(),
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "Screening has existing reservations.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Theory]
    [InlineData(0, "2030-06-15T21:00:00")]
    [InlineData(-1, "2030-06-15T21:00:00")]
    [InlineData(2, "")]
    [InlineData(2, "   ")]
    [InlineData(2, " 2030-06-15T21:00:00 ")]
    [InlineData(2, "tomorrow evening")]
    [InlineData(2, "2026-12-05 21:00:00")]
    [InlineData(2, "2026-12-05T21:00:00Z")]
    public async Task UpdateScreening_InvalidRequest_Returns400AndDoesNotCallTheServer(
        long movieId,
        string startTime)
    {
        var service = new FakeScreeningService();
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            42,
            new UpdateScreeningRequestDto(movieId, startTime),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.UpdateCalls);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-3)]
    public async Task UpdateScreening_InvalidScreeningId_Returns400AndDoesNotCallTheServer(
        long screeningId)
    {
        var service = new FakeScreeningService();
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            screeningId,
            ValidUpdate(),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "screeningId",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.UpdateCalls);
    }

    [Fact]
    public async Task UpdateScreening_ServerRejectsTheChange_Returns400WithMessage()
    {
        var service = new FakeScreeningService
        {
            UpdateHandler = (_, _) => Task.FromResult(new UpdateScreeningResponse
            {
                Success = false,
                Message = "Screening has existing reservations."
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            42,
            ValidUpdate(),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Screening has existing reservations.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task UpdateScreening_GrpcUnavailable_Returns503()
    {
        var service = new FakeScreeningService
        {
            UpdateHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.UpdateScreening(
            42,
            ValidUpdate(),
            CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Contains(
            "unavailable",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    // --- Cancellation --------------------------------------------------------

    private static FakeScreeningService SuccessfulCancelService() =>
        new()
        {
            CancelHandler = (_, _) => Task.FromResult(new CancelScreeningResponse
            {
                Success = true,
                Message = "Screening cancelled successfully."
            })
        };

    [Fact]
    public async Task CancelScreening_ValidRequest_Returns204()
    {
        var service = SuccessfulCancelService();
        var controller = CreateController(service);

        IActionResult result = await controller.CancelScreening(
            42,
            CancellationToken.None);

        Assert.IsType<NoContentResult>(result);
        Assert.Equal(1, service.CancelCalls);
        Assert.Equal(42, service.LastCancelRequest!.ScreeningId);
    }

    [Fact]
    public async Task CancelScreening_UnknownScreening_Returns404()
    {
        var service = new FakeScreeningService
        {
            CancelHandler = (_, _) => throw RpcError(
                StatusCode.NotFound,
                "Screening not found.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelScreening(
            999,
            CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Screening not found.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CancelScreening_StartedScreening_Returns409WithServerMessage()
    {
        var service = new FakeScreeningService
        {
            CancelHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "A screening that has already started cannot be cancelled.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelScreening(
            42,
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "A screening that has already started cannot be cancelled.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CancelScreening_ScreeningWithReservations_Returns409()
    {
        var service = new FakeScreeningService
        {
            CancelHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "Screening has existing reservations.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelScreening(
            42,
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "Screening has existing reservations.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-3)]
    public async Task CancelScreening_InvalidScreeningId_Returns400AndDoesNotCallTheServer(
        long screeningId)
    {
        var service = new FakeScreeningService();
        var controller = CreateController(service);

        IActionResult result = await controller.CancelScreening(
            screeningId,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "screeningId",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.CancelCalls);
    }

    [Fact]
    public async Task CancelScreening_ServerRejectsTheCancellation_Returns400WithMessage()
    {
        var service = new FakeScreeningService
        {
            CancelHandler = (_, _) => Task.FromResult(new CancelScreeningResponse
            {
                Success = false,
                Message = "Screening has an associated voting session."
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelScreening(
            42,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Screening has an associated voting session.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CancelScreening_GrpcUnexpectedFailure_Returns502WithoutDetails()
    {
        var service = new FakeScreeningService
        {
            CancelHandler = (_, _) => throw RpcError(
                StatusCode.Internal,
                "java.lang.IllegalStateException: connection pool exhausted")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelScreening(
            42,
            CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);

        string error = Serialize(badGateway.Value).GetProperty("error").GetString()!;
        Assert.DoesNotContain("IllegalStateException", error);
    }
}
