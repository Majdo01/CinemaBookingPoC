namespace CinemaApi.DTOs;

public sealed record CreateMovieProposalDto(
    long MovieId,
    string? Description);
