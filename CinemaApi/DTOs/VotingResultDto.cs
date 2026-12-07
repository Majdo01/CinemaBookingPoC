namespace CinemaApi.DTOs;

public sealed record VotingResultDto(
    long ProposalId,
    long VotingSessionId,
    string MovieTitle,
    string Description,
    long VoteCount);