using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

/// <summary>
/// The administrator view of one screening's reservations: every reservation
/// with the student's details, ordered by seat.
/// </summary>
public class AdminReservationsControllerTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    private static AdminReservationsController CreateController(
        FakeReservationService service) =>
        new(service, NullLogger<AdminReservationsController>.Instance);

    private static FakeReservationService ServiceWithTwoReservations() =>
        new()
        {
            GetHandler = (_, _) => Task.FromResult(new ReservedSeatsResponse
            {
                Reservations =
                {
                    new Reservation
                    {
                        Id = 5,
                        ScreeningId = 10,
                        SeatNumber = "B2",
                        FirstName = "Grace",
                        LastName = "Hopper",
                        StudentEmail = "grace@via.dk"
                    },
                    new Reservation
                    {
                        Id = 4,
                        ScreeningId = 10,
                        SeatNumber = "A5",
                        FirstName = "Ada",
                        LastName = "Lovelace",
                        StudentEmail = "ada@via.dk"
                    }
                }
            })
        };

    [Fact]
    public async Task ReturnsEveryReservationWithTheStudentDetails()
    {
        FakeReservationService service = ServiceWithTwoReservations();
        AdminReservationsController controller = CreateController(service);

        IActionResult result = await controller.GetReservations(10, CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        var body = Assert.IsAssignableFrom<IEnumerable<object>>(ok.Value).ToList();
        Assert.Equal(2, body.Count);

        // Ordered by seat, so the administrator reads the list in seat order.
        JsonElement first = Serialize(body[0]);
        Assert.Equal("A5", first.GetProperty("seatNumber").GetString());
        Assert.Equal("Ada", first.GetProperty("firstName").GetString());
        Assert.Equal("Lovelace", first.GetProperty("lastName").GetString());
        Assert.Equal("ada@via.dk", first.GetProperty("studentEmail").GetString());
        Assert.Equal(10, first.GetProperty("screeningId").GetInt64());

        JsonElement second = Serialize(body[1]);
        Assert.Equal("B2", second.GetProperty("seatNumber").GetString());

        Assert.Equal(1, service.GetCalls);
        Assert.Equal(10, service.LastGetRequest!.ScreeningId);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-3)]
    public async Task AnInvalidScreeningIdReturns400WithoutCallingTheServer(long screeningId)
    {
        FakeReservationService service = ServiceWithTwoReservations();
        AdminReservationsController controller = CreateController(service);

        IActionResult result = await controller.GetReservations(
            screeningId, CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.GetCalls);
    }

    [Fact]
    public async Task AnUnknownScreeningReturns404()
    {
        var service = new FakeReservationService
        {
            GetHandler = (_, _) => throw new RpcException(
                new Status(StatusCode.NotFound, "Screening 99 does not exist."))
        };
        AdminReservationsController controller = CreateController(service);

        IActionResult result = await controller.GetReservations(99, CancellationToken.None);

        var notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
    }

    [Fact]
    public async Task AnUnavailableServerReturns503()
    {
        var service = new FakeReservationService
        {
            GetHandler = (_, _) => throw new RpcException(
                new Status(StatusCode.Unavailable, "Error connecting to subchannel."))
        };
        AdminReservationsController controller = CreateController(service);

        IActionResult result = await controller.GetReservations(10, CancellationToken.None);

        var unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
    }
}
