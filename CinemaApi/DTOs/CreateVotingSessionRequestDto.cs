namespace CinemaApi.DTOs;

public sealed record CreateVotingSessionRequestDto(
    long ScreeningId,
    List<CreateMovieProposalDto> Proposals);