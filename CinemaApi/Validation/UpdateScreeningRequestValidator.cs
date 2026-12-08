using CinemaApi.DTOs;

namespace CinemaApi.Validation;

/// <summary>
/// Validates Update Screening requests before they are forwarded over gRPC.
/// </summary>
public class UpdateScreeningRequestValidator
{
    public const string StartTimeFormat =
        CreateScreeningRequestValidator.StartTimeFormat;

    public static IReadOnlyList<string> Validate(
        UpdateScreeningRequestDto? request)
    {
        var errors = new List<string>();

        if (request is null)
        {
            errors.Add("A request body is required.");
            return errors;
        }

        if (request.MovieId <= 0)
        {
            errors.Add("movieId must identify a movie from the catalogue.");
        }

        if (string.IsNullOrWhiteSpace(request.StartTime))
        {
            errors.Add("startTime must not be empty.");
        }
        else if (!CreateScreeningRequestValidator.IsValidStartTime(
                     request.StartTime))
        {
            errors.Add(
                $"startTime must be a valid date and time in the format {StartTimeFormat} " +
                "(for example 2026-12-05T21:00:00).");
        }

        return errors;
    }
}