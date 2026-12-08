using Cinema.Grpc;
using CinemaApi.Helpers;
using CinemaApi.Services;
using Grpc.Core;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;

namespace CinemaApi.Controllers;

/// <summary>
/// The administrator view of one screening's reservations.
///
/// <para>The public seat map endpoint
/// (<c>GET api/screenings/{id}/reservations</c>) stays open because every
/// student needs it to pick a free seat, and it keeps returning exactly what it
/// returned before. This endpoint is the administrative one: it is protected by
/// the ADMIN role and is the only place where all reservations with the
/// students' details can be read.</para>
/// </summary>
[ApiController]
[Route("api/admin/screenings/{screeningId:long}/reservations")]
[Authorize(Roles = AdminRoles.Admin)]
public class AdminReservationsController : ControllerBase
{
    private readonly IReservationService reservationService;
    private readonly ILogger<AdminReservationsController> logger;

    public AdminReservationsController(
        IReservationService reservationService,
        ILogger<AdminReservationsController> logger)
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

            return Ok(response.Reservations
                .OrderBy(reservation => reservation.SeatNumber, StringComparer.OrdinalIgnoreCase)
                .Select(reservation => new
                {
                    reservation.Id,
                    reservation.ScreeningId,
                    reservation.SeatNumber,
                    reservation.FirstName,
                    reservation.LastName,
                    reservation.StudentEmail
                }));
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "loading the reservations of a screening for an administrator");
        }
    }
}
