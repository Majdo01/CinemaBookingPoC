namespace CinemaApi.DTOs;

/// <summary>
/// Body of POST api/screenings/{screeningId}/reservations. The screening is
/// part of the route, so it is not repeated in the body.
/// </summary>
public sealed record CreateReservationRequestDto(
    string FirstName,
    string LastName,
    string StudentEmail,
    string SeatNumber);
