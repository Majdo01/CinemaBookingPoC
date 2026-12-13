using CinemaApi.DTOs;

namespace CinemaApi.Validation;

/// <summary>
/// The request body must be present.
/// The planned start time must be a valid ISO-8601 local date-time more than
/// 24 hours in the future.
/// The room must be the only screening room of the cinema.
/// Between one and three movie proposals must be provided.
/// Every proposal must select a movie from the catalogue.
/// The movies must be different.
/// Every proposal must have a description of at most 255 characters.
/// </summary>
public class CreateVotingSessionRequestValidator
{
    public const int MinProposals = 1;
    public const int MaxProposals = 3;
    public const int MaxTextLength = 255;

    public static IReadOnlyList<string> Validate(
        CreateVotingSessionRequestDto? request)
    {
        var errors = new List<string>();

        if (request is null)
        {
            errors.Add("A request body is required.");
            return errors;
        }

        string startTime = request.StartTime?.Trim() ?? string.Empty;

        if (startTime.Length == 0)
        {
            errors.Add("The planned start time is required.");
        }
        else if (!DateTime.TryParse(
            startTime,
            System.Globalization.CultureInfo.InvariantCulture,
            System.Globalization.DateTimeStyles.None,
            out DateTime parsed))
        {
            errors.Add("The planned start time must be a valid ISO-8601 local date-time.");
        }
        else if (parsed <= DateTime.Now.AddHours(24))
        {
            errors.Add(
                "Voting must be published more than 24 hours before the planned screening.");
        }

        string room = request.Room?.Trim() ?? string.Empty;

        if (room.Length == 0)
        {
            // The cinema has one room; the client may omit it.
        }
        else if (!string.Equals(
            room,
            "Auditorium 2",
            StringComparison.OrdinalIgnoreCase))
        {
            errors.Add("The cinema has only one screening room: Auditorium 2.");
        }

        if (request.Proposals is null || request.Proposals.Count < MinProposals)
        {
            errors.Add("At least one movie proposal is required.");
            return errors;
        }

        if (request.Proposals.Count > MaxProposals)
        {
            errors.Add("No more than three movie proposals are allowed.");
            return errors;
        }

        var selectedMovieIds = new HashSet<long>();
        var duplicateReported = false;

        foreach (var proposal in request.Proposals)
        {
            if (proposal is null)
            {
                errors.Add("Movie proposal cannot be null.");
                continue;
            }

            if (proposal.MovieId <= 0)
            {
                errors.Add("Every proposal must select a movie from the catalogue.");
            }
            else if (!selectedMovieIds.Add(proposal.MovieId) && !duplicateReported)
            {
                errors.Add(
                    "The same movie cannot be proposed twice in one voting session.");
                duplicateReported = true;
            }

            string description = proposal.Description?.Trim() ?? string.Empty;

            if (description.Length == 0)
            {
                errors.Add("Movie description is required.");
            }

            if (description.Length > MaxTextLength)
            {
                errors.Add("A description cannot exceed 255 characters.");
            }
        }

        return errors;
    }
}