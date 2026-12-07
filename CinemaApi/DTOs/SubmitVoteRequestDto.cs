namespace CinemaApi.DTOs;

public sealed record SubmitVoteRequestDto(
    long MovieProposalId,
    string StudentEmail);