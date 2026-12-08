namespace CinemaApi.DTOs;

public record UpdateScreeningRequestDto(
    long MovieId,
    string StartTime);