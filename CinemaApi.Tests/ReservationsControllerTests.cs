using System.Reflection;
using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using CinemaApi.DTOs;
using CinemaApi.Services;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

public class ReservationsControllerTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static ReservationsController CreateController(IReservationService service) =>
        new(service, NullLogger<ReservationsController>.Instance);

    private static CreateReservationRequestDto ValidRequest() =>
        new("Ada", "Lovelace", "ada@via.dk", "A5");

    private static RpcException RpcError(StatusCode statusCode, string detail) =>
        new(new Status(statusCode, detail));

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    private static FakeReservationService SuccessfulCreateService() =>
        new()
        {
            CreateHandler = (request, _) => Task.FromResult(new CreateReservationResponse
            {
                Success = true,
                Message = "Reservation created successfully.",
                Reservation = new Reservation
                {
                    Id = 77,
                    ScreeningId = request.ScreeningId,
                    SeatNumber = request.SeatNumber,
                    FirstName = request.FirstName,
                    LastName = request.LastName,
                    StudentEmail = request.StudentEmail
                }
            })
        };

    [Fact]
    public void ControllerRoutesMatchTheRoutesTheClientCalls()
    {
        RouteAttribute? route = typeof(ReservationsController)
            .GetCustomAttribute<RouteAttribute>();

        Assert.NotNull(route);
        Assert.Equal(
            "api/screenings/{screeningId:long}/reservations",
            route!.Template);

        MethodInfo create = typeof(ReservationsController)
            .GetMethod(nameof(ReservationsController.CreateReservation))!;
        MethodInfo get = typeof(ReservationsController)
            .GetMethod(nameof(ReservationsController.GetReservations))!;

        Assert.NotNull(create.GetCustomAttribute<HttpPostAttribute>());
        Assert.NotNull(get.GetCustomAttribute<HttpGetAttribute>());
    }

    [Fact]
    public async Task CreateReservation_ValidRequest_Returns201WithTheSavedReservation()
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            ValidRequest(),
            CancellationToken.None);

        var created = Assert.IsType<CreatedResult>(result);
        Assert.Equal(201, created.StatusCode);
        Assert.Equal("/api/screenings/10/reservations", created.Location);

        JsonElement body = Serialize(created.Value);
        Assert.Equal(77, body.GetProperty("id").GetInt64());
        Assert.Equal(10, body.GetProperty("screeningId").GetInt64());
        Assert.Equal("A5", body.GetProperty("seatNumber").GetString());
        Assert.Equal("Ada", body.GetProperty("firstName").GetString());
        Assert.Equal("Lovelace", body.GetProperty("lastName").GetString());
        Assert.Equal("ada@via.dk", body.GetProperty("studentEmail").GetString());

        Assert.Equal(1, service.CreateCalls);
    }

    [Fact]
    public async Task CreateReservation_MapsEveryFieldToTheGrpcRequest()
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        await controller.CreateReservation(
            42,
            new CreateReservationRequestDto(
                "  Ada  ",
                "  Lovelace ",
                "  ADA@VIA.dk ",
                " a5 "),
            CancellationToken.None);

        CreateReservationRequest sent = service.LastCreateRequest!;
        Assert.Equal(42, sent.ScreeningId);
        Assert.Equal("a5", sent.SeatNumber);
        Assert.Equal("Ada", sent.FirstName);
        Assert.Equal("Lovelace", sent.LastName);
        Assert.Equal("ada@via.dk", sent.StudentEmail);
    }

    [Fact]
    public async Task CreateReservation_MissingStudentDetails_Returns400()
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            new CreateReservationRequestDto(null!, null!, null!, null!),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);

        string error = Serialize(badRequest.Value).GetProperty("error").GetString()!;
        Assert.Contains("firstName", error);
        Assert.Contains("lastName", error);
        Assert.Contains("studentEmail", error);
        Assert.Contains("seatNumber", error);
        Assert.Equal(0, service.CreateCalls);
    }

    [Theory]
    [InlineData("ada")]
    [InlineData("ada@")]
    [InlineData("@via.dk")]
    [InlineData("ada@via")]
    [InlineData("ada via.dk")]
    public async Task CreateReservation_InvalidEmail_Returns400(string email)
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            new CreateReservationRequestDto("Ada", "Lovelace", email, "A5"),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "studentEmail",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.CreateCalls);
    }

    [Fact]
    public async Task CreateReservation_InvalidScreeningId_Returns400()
    {
        var service = SuccessfulCreateService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            0,
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "screeningId",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.CreateCalls);
    }

    [Fact]
    public async Task CreateReservation_OccupiedSeat_Returns409WithServerMessage()
    {
        var service = new FakeReservationService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.AlreadyExists,
                "Seat A5 is already reserved for this screening.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            ValidRequest(),
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "Seat A5 is already reserved for this screening.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateReservation_StudentAlreadyReserved_Returns409()
    {
        var service = new FakeReservationService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.AlreadyExists,
                "The student ada@via.dk already has a reservation for this screening.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            ValidRequest(),
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Contains(
            "already has a reservation",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateReservation_UnknownScreening_Returns404()
    {
        var service = new FakeReservationService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.NotFound,
                "Screening 99 does not exist.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            99,
            ValidRequest(),
            CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Screening 99 does not exist.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateReservation_ScreeningAlreadyStarted_Returns409WithTheServerMessage()
    {
        // The Java service rejects a booking once the screening's start time is
        // reached and reports FAILED_PRECONDITION.
        var service = new FakeReservationService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "Reservations are closed because the screening has already started or passed.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            ValidRequest(),
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);

        string error = Serialize(conflict.Value).GetProperty("error").GetString()!;
        Assert.Contains("already started or passed", error);
    }

    [Fact]
    public async Task CreateReservation_GrpcUnavailable_Returns503()
    {
        var service = new FakeReservationService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            ValidRequest(),
            CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Contains(
            "unavailable",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateReservation_GrpcUnexpectedFailure_Returns502WithoutDetails()
    {
        var service = new FakeReservationService
        {
            CreateHandler = (_, _) => throw RpcError(
                StatusCode.Internal,
                "java.lang.IllegalStateException: connection pool exhausted")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateReservation(
            10,
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);

        string error = Serialize(badGateway.Value).GetProperty("error").GetString()!;
        Assert.DoesNotContain("IllegalStateException", error);
    }

    [Fact]
    public async Task GetReservations_ReturnsOnlyTheReservedSeats()
    {
        var service = new FakeReservationService
        {
            GetHandler = (_, _) => Task.FromResult(new ReservedSeatsResponse
            {
                Reservations =
                {
                    new Reservation
                    {
                        Id = 5,
                        ScreeningId = 10,
                        SeatNumber = "A1",
                        FirstName = "Ada",
                        LastName = "Lovelace",
                        StudentEmail = "ada@via.dk"
                    },
                    new Reservation
                    {
                        Id = 6,
                        ScreeningId = 10,
                        SeatNumber = "B2",
                        FirstName = "Grace",
                        LastName = "Hopper",
                        StudentEmail = "grace@via.dk"
                    }
                }
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservations(10, CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        var body = Assert.IsAssignableFrom<IEnumerable<object>>(ok.Value).ToList();
        Assert.Equal(2, body.Count);

        JsonElement first = Serialize(body[0]);
        Assert.Equal(5, first.GetProperty("id").GetInt64());
        Assert.Equal(10, first.GetProperty("screeningId").GetInt64());
        Assert.Equal("A1", first.GetProperty("seatNumber").GetString());

        // The seat map is public: it must not expose the students' details.
        Assert.False(first.TryGetProperty("firstName", out _));
        Assert.False(first.TryGetProperty("lastName", out _));
        Assert.False(first.TryGetProperty("studentEmail", out _));

        Assert.Equal(1, service.GetCalls);
        Assert.Equal(10, service.LastGetRequest!.ScreeningId);
    }

    [Fact]
    public async Task GetReservations_UnknownScreening_Returns404()
    {
        var service = new FakeReservationService
        {
            GetHandler = (_, _) => throw RpcError(
                StatusCode.NotFound,
                "Screening 99 does not exist.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservations(99, CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
    }

    [Fact]
    public async Task GetReservations_GrpcUnavailable_Returns503()
    {
        var service = new FakeReservationService
        {
            GetHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservations(10, CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
    }

    [Fact]
    public async Task GetReservations_InvalidScreeningId_Returns400WithoutCallingTheService()
    {
        var service = new FakeReservationService();
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservations(0, CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.GetCalls);
    }

    [Fact]
    public void EmailLookupAndCancellationRoutesMatchTheDocumentedApi()
    {
        // The Blazor cancellation page calls exactly these two routes.
        MethodInfo byEmail = typeof(ReservationsController)
            .GetMethod(nameof(ReservationsController.GetReservationsByEmail))!;
        MethodInfo cancel = typeof(ReservationsController)
            .GetMethod(nameof(ReservationsController.CancelReservation))!;

        Assert.Equal(
            "~/api/reservations/{email}",
            byEmail.GetCustomAttribute<HttpGetAttribute>()!.Template);
        Assert.Equal(
            "~/api/reservations/{reservationId:long}",
            cancel.GetCustomAttribute<HttpDeleteAttribute>()!.Template);
    }

    [Fact]
    public async Task GetReservationsByEmail_ReturnsTheReservationsWithScreeningDetails()
    {
        var service = new FakeReservationService
        {
            GetByEmailHandler = (_, _) => Task.FromResult(
                EmailReservationsResponse())
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservationsByEmail(
            "  ADA@VIA.dk ",
            CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        List<object> body = Assert
            .IsAssignableFrom<IEnumerable<object>>(ok.Value)
            .ToList();
        Assert.Single(body);

        JsonElement reservation = Serialize(body[0]);
        Assert.Equal(5, reservation.GetProperty("id").GetInt64());
        Assert.Equal(10, reservation.GetProperty("screeningId").GetInt64());
        Assert.Equal("A5", reservation.GetProperty("seatNumber").GetString());
        Assert.Equal("Ada", reservation.GetProperty("firstName").GetString());
        Assert.Equal("Lovelace", reservation.GetProperty("lastName").GetString());
        Assert.Equal("ada@via.dk", reservation.GetProperty("studentEmail").GetString());

        // Everything the cancellation page shows about the screening.
        Assert.Equal(
            "Dune: Part Two",
            reservation.GetProperty("movieTitle").GetString());
        Assert.Equal(
            "2026-12-05T21:00:00",
            reservation.GetProperty("startTime").GetString());
        Assert.Equal("Sal 2", reservation.GetProperty("room").GetString());

        Assert.Equal(1, service.GetByEmailCalls);
        Assert.Equal(
            "ada@via.dk",
            service.LastGetByEmailRequest!.StudentEmail);
        Assert.Equal(0, service.CancelCalls);
    }

    [Fact]
    public async Task GetReservationsByEmail_StudentWithoutReservations_ReturnsAnEmptyList()
    {
        var service = new FakeReservationService
        {
            GetByEmailHandler = (_, _) => Task.FromResult(
                new GetReservationsByEmailResponse())
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservationsByEmail(
            "grace@via.dk",
            CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        Assert.Empty(Assert.IsAssignableFrom<IEnumerable<object>>(ok.Value));
    }

    [Fact]
    public async Task GetReservationsByEmail_MissingEmail_Returns400WithAnErrorBody()
    {
        var service = new FakeReservationService();
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservationsByEmail(
            "   ",
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Email is required.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.GetByEmailCalls);
    }

    [Fact]
    public async Task GetReservationsByEmail_InvalidEmail_Returns400WithTheServerMessage()
    {
        var service = new FakeReservationService
        {
            GetByEmailHandler = (_, _) => throw RpcError(
                StatusCode.InvalidArgument,
                "Student email must be a valid email address")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservationsByEmail(
            "ada@via",
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Student email must be a valid email address",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task GetReservationsByEmail_GrpcUnavailable_Returns503()
    {
        var service = new FakeReservationService
        {
            GetByEmailHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.GetReservationsByEmail(
            "ada@via.dk",
            CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
    }

    [Fact]
    public async Task CancelReservation_OwnReservation_Returns200WithTheServerMessage()
    {
        var service = new FakeReservationService
        {
            CancelHandler = (_, _) => Task.FromResult(new CancelReservationResponse
            {
                Success = true,
                Message = "Reservation cancelled successfully."
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelReservation(
            5L,
            "  ADA@VIA.dk ",
            CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        JsonElement body = Serialize(ok.Value);
        Assert.True(body.GetProperty("success").GetBoolean());
        Assert.Equal(
            "Reservation cancelled successfully.",
            body.GetProperty("message").GetString());

        Assert.Equal(1, service.CancelCalls);
        Assert.Equal(5, service.LastCancelRequest!.ReservationId);
        // The student's address is part of the request, so the server can
        // verify ownership.
        Assert.Equal("ada@via.dk", service.LastCancelRequest.StudentEmail);
    }

    [Fact]
    public async Task CancelReservation_UnknownOrOtherStudentsReservation_Returns404WithTheServerMessage()
    {
        var service = new FakeReservationService
        {
            CancelHandler = (_, _) => throw RpcError(
                StatusCode.NotFound,
                "The reservation does not exist or is no longer active.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelReservation(
            5L,
            "grace@via.dk",
            CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "The reservation does not exist or is no longer active.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CancelReservation_InvalidId_Returns400WithoutCallingTheService()
    {
        var service = new FakeReservationService();
        var controller = CreateController(service);

        IActionResult result = await controller.CancelReservation(
            0L,
            "ada@via.dk",
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.CancelCalls);
    }

    [Fact]
    public async Task CancelReservation_MissingEmail_Returns400WithoutCallingTheService()
    {
        var service = new FakeReservationService();
        var controller = CreateController(service);

        IActionResult result = await controller.CancelReservation(
            5L,
            "",
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Email is required.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.CancelCalls);
    }

    [Fact]
    public async Task CancelReservation_RejectedRequest_Returns400WithTheMessage()
    {
        var service = new FakeReservationService
        {
            CancelHandler = (_, _) => Task.FromResult(new CancelReservationResponse
            {
                Success = false,
                Message = "The reservation could not be cancelled."
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelReservation(
            5L,
            "ada@via.dk",
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "The reservation could not be cancelled.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CancelReservation_GrpcUnavailable_Returns503()
    {
        var service = new FakeReservationService
        {
            CancelHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelReservation(
            5L,
            "ada@via.dk",
            CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
    }

    [Fact]
    public async Task CancelReservation_GrpcUnexpectedFailure_Returns502WithoutDetails()
    {
        var service = new FakeReservationService
        {
            CancelHandler = (_, _) => throw RpcError(
                StatusCode.Internal,
                "java.lang.IllegalStateException: connection pool exhausted")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CancelReservation(
            5L,
            "ada@via.dk",
            CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);

        string error = Serialize(badGateway.Value).GetProperty("error").GetString()!;
        Assert.DoesNotContain("IllegalStateException", error);
    }

    private static GetReservationsByEmailResponse EmailReservationsResponse() =>
        new()
        {
            Reservations =
            {
                new ReservationDetails
                {
                    Reservation = new Reservation
                    {
                        Id = 5,
                        ScreeningId = 10,
                        SeatNumber = "A5",
                        FirstName = "Ada",
                        LastName = "Lovelace",
                        StudentEmail = "ada@via.dk"
                    },
                    Screening = new Screening
                    {
                        Id = 10,
                        MovieTitle = "Dune: Part Two",
                        StartTime = "2026-12-05T21:00:00",
                        Room = "Sal 2"
                    }
                }
            }
        };
}
