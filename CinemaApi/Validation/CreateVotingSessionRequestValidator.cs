using CinemaApi.DTOs;

namespace CinemaApi.Validation;

/// <summary>
/// The request body must be present.
/// The screening ID must be greater than zero.
/// Exactly three movie proposals must be provided.
/// Every proposal must select a movie from the catalogue.
/// The three movies must be different.
/// Every proposal must have a description of at most 255 characters.
/// </summary>
public class CreateVotingSessionRequestValidator
{
    public const int RequiredProposals = 3;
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

        if (request.ScreeningId <= 0)
        {
            errors.Add("Screening ID must be greater than 0.");
        }

        if (request.Proposals == null || request.Proposals.Count != RequiredProposals)
        {
            errors.Add("Exactly three movie proposals are required.");
            return errors;
        }

        var selectedMovieIds = new HashSet<long>();
        var duplicateReported = false;

        foreach (var proposal in request.Proposals)
        {
            if (proposal == null)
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

            // The value that is sent is trimmed, so the limit is checked
            // against the value that will actually be stored.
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
