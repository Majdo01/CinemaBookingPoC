namespace CinemaApi.DTOs;

// movieId is the catalogue movie the screening shows. room is accepted only so
// a caller that still sends one gets a readable error when it is not
// Auditorium 2; the Java service assigns the room.
public sealed record CreateScreeningRequestDto(
    long MovieId,
    string StartTime,
    string? Room);
