using Cinema.Grpc;
using CinemaApi.DTOs;
using CinemaApi.Helpers;
using CinemaApi.Services;
using CinemaApi.Validation;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;

namespace CinemaApi.Controllers;

/// <summary>
/// Reservations of one screening:
///   GET  api/screenings/{screeningId}/reservations
///   POST api/screenings/{screeningId}/reservations
///   GET  api/reservations/{email}
///   DELETE api/reservations/{reservationId}?email={email}
/// The same routes the Blazor client calls.
/// </summary>
[ApiController]
[Route("api/screenings/{screeningId:long}/reservations")]
public class ReservationsController : ControllerBase
{
    private readonly IReservationService reservationService;
    private readonly ILogger<ReservationsController> logger;

    public ReservationsController(
        IReservationService reservationService,
        ILogger<ReservationsController> logger)
    {
        this.reservationService = reservationService;
        this.logger = logger;
    }

    [HttpGet]
    public async Task<IActionResult> GetReservations(
        long screeningId,
        CancellationToken cancellationToken)
    {
        if (screeningId <= 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "screeningId must be greater than 0.");
        }

        try
        {
            var response = await reservationService.GetReservedSeatsAsync(
                new ReservedSeatsRequest
                {
                    ScreeningId = screeningId
                },
                cancellationToken);

            // The seat map is public, so it exposes which seats are taken and
            // nothing about the students. Their details are only available
            // through the administrator endpoint.
            var reservations = response.Reservations.Select(reservation => new
            {
                reservation.Id,
                reservation.ScreeningId,
                reservation.SeatNumber
            });

            return Ok(reservations);
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(exception, logger, "getting reserved seats");
        }
    }
    
    [HttpGet("~/api/reservations/{email}")]
    public async Task<IActionResult> GetReservationsByEmail(
        string email,
        CancellationToken cancellationToken)
    {
        if (string.IsNullOrWhiteSpace(email))
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "Email is required.");
        }

        try
        {
            var response = await reservationService.GetReservationsByEmailAsync(
                new GetReservationsByEmailRequest
                {
                    StudentEmail = email.Trim().ToLowerInvariant()
                },
                cancellationToken);

            var reservations = response.Reservations.Select(details => new
            {
                details.Reservation.Id,
                details.Reservation.ScreeningId,
                details.Reservation.SeatNumber,
                details.Reservation.FirstName,
                details.Reservation.LastName,
                details.Reservation.StudentEmail,
                details.Screening.MovieTitle,
                details.Screening.StartTime,
                details.Screening.Room
            });

            return Ok(reservations);
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "getting reservations by email");
        }
    }

    [HttpPost]
    public async Task<IActionResult> CreateReservation(
        long screeningId,
        [FromBody] CreateReservationRequestDto request,
        CancellationToken cancellationToken)
    {
        IReadOnlyList<string> validationErrors =
            CreateReservationRequestValidator.Validate(request, screeningId);

        if (validationErrors.Count > 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                string.Join(" ", validationErrors));
        }

        try
        {
            var response = await reservationService.CreateReservationAsync(
                new CreateReservationRequest
                {
                    ScreeningId = screeningId,
                    SeatNumber = request.SeatNumber.Trim(),
                    FirstName = request.FirstName.Trim(),
                    LastName = request.LastName.Trim(),
                    // Normalising here as well keeps every caller of the API
                    // from creating a second reservation with different casing.
                    StudentEmail = request.StudentEmail.Trim().ToLowerInvariant()
                },
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    string.IsNullOrWhiteSpace(response.Message)
                        ? "The reservation could not be created."
                        : response.Message);
            }

            return Created(
                $"/api/screenings/{screeningId}/reservations",
                new
                {
                    response.Reservation.Id,
                    response.Reservation.ScreeningId,
                    response.Reservation.SeatNumber,
                    response.Reservation.FirstName,
                    response.Reservation.LastName,
                    response.Reservation.StudentEmail
                });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(exception, logger, "creating a reservation");
        }
    }
    
    [HttpDelete("~/api/reservations/{reservationId:long}")]
    public async Task<IActionResult> CancelReservation(
        long reservationId,
        [FromQuery] string email,
        CancellationToken cancellationToken)
    {
        if (reservationId <= 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "Reservation ID must be greater than zero.");
        }

        if (string.IsNullOrWhiteSpace(email))
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                "Email is required.");
        }

        try
        {
            var response = await reservationService.CancelReservationAsync(
                new CancelReservationRequest
                {
                    ReservationId = reservationId,
                    StudentEmail = email.Trim().ToLowerInvariant()
                },
                cancellationToken);

            if (!response.Success)
            {
                return GrpcErrorHandler.Error(
                    StatusCodes.Status400BadRequest,
                    string.IsNullOrWhiteSpace(response.Message)
                        ? "The reservation could not be cancelled."
                        : response.Message);
            }

            return Ok(new
            {
                response.Success,
                response.Message
            });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "cancelling reservation");
        }
    }
}
