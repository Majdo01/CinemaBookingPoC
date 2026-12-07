using CinemaApi.DTOs;

namespace CinemaApi.Validation;

/// <summary>
/// The screening ID must be greater than zero.
/// Exactly three movie proposals must be provided.
/// Each movie proposal must have a title.
/// Each movie proposal must have a description.
/// The title and description cannot exceed 255 characters.
/// </summary>
public class CreateVotingSessionRequestValidator
{
    public static IReadOnlyList<string> Validate(
        CreateVotingSessionRequestDto request)
    {
        var errors = new List<string>();

        if (request.ScreeningId <= 0)
        {
            errors.Add("Screening ID must be greater than 0.");
        }

        if (request.Proposals == null || request.Proposals.Count != 3)
        {
            errors.Add("Exactly three movie proposals are required.");
            return errors;
        }

        foreach (var proposal in request.Proposals)
        {
            if (proposal == null)
            {
                errors.Add("Movie proposal cannot be null.");
                continue;
            }

            if (string.IsNullOrWhiteSpace(proposal.MovieTitle))
            {
                errors.Add("Movie title is required.");
            }

            if (string.IsNullOrWhiteSpace(proposal.Description))
            {
                errors.Add("Movie description is required.");
            }

            if (proposal.MovieTitle?.Length > 255 ||
                proposal.Description?.Length > 255)
            {
                errors.Add("Title and description cannot exceed 255 characters.");
            }
        }

        return errors;
    }
}