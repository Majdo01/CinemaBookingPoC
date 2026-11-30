using System.Text.RegularExpressions;
using CinemaApi.DTOs;

namespace CinemaApi.Validation;

/// <summary>
/// Validates Create Reservation requests before they are forwarded over gRPC.
/// The Java application server repeats these checks and owns the final word.
/// </summary>
public static class CreateReservationRequestValidator
{
    /// <summary>Length of the VARCHAR(255) columns in the reservations table.</summary>
    public const int MaxTextLength = 255;

    private static readonly Regex EmailPattern = new(
        @"^[^@\s]+@[^@\s]+\.[^@\s]+$",
        RegexOptions.Compiled);

    public static IReadOnlyList<string> Validate(
        CreateReservationRequestDto? request,
        long screeningId)
    {
        var errors = new List<string>();

        if (screeningId <= 0)
        {
            errors.Add("screeningId must be greater than 0.");
        }

        if (request is null)
        {
            errors.Add("A request body is required.");
            return errors;
        }

        ValidateName(request.FirstName, "firstName", errors);
        ValidateName(request.LastName, "lastName", errors);

        string email = request.StudentEmail?.Trim() ?? string.Empty;

        if (email.Length == 0)
        {
            errors.Add("studentEmail must not be empty.");
        }
        else if (email.Length > MaxTextLength)
        {
            errors.Add($"studentEmail must be at most {MaxTextLength} characters.");
        }
        else if (!EmailPattern.IsMatch(email))
        {
            errors.Add("studentEmail must be a valid email address.");
        }

        if (string.IsNullOrWhiteSpace(request.SeatNumber))
        {
            errors.Add("seatNumber must not be empty.");
        }
        else if (request.SeatNumber.Trim().Length > MaxTextLength)
        {
            errors.Add($"seatNumber must be at most {MaxTextLength} characters.");
        }

        return errors;
    }

    private static void ValidateName(string? value, string field, List<string> errors)
    {
        if (string.IsNullOrWhiteSpace(value))
        {
            errors.Add($"{field} must not be empty.");
        }
        else if (value.Trim().Length > MaxTextLength)
        {
            errors.Add($"{field} must be at most {MaxTextLength} characters.");
        }
    }
}
