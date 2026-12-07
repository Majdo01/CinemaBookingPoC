namespace CinemaApi.DTOs;

public sealed record VotingResultDto(
    long ProposalId,
    long VotingSessionId,
    long MovieId,
    string MovieTitle,
    string Description,
    long VoteCount);
