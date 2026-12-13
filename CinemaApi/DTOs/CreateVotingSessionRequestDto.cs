namespace CinemaApi.DTOs;

// The values are optional in the record itself: model binding fills them from
// the request body, which may omit a field or send null, and the validator
// reports those cases as 400 instead of letting a null reach the gRPC call.
public sealed record CreateVotingSessionRequestDto(
    string? StartTime,
    string? Room,
    List<CreateMovieProposalDto?>? Proposals);