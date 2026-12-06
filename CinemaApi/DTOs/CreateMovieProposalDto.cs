namespace CinemaApi.DTOs;

public sealed record CreateMovieProposalDto(
    string MovieTitle,
    string Description);