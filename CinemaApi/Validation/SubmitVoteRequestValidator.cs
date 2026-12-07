using System.Text.RegularExpressions;
using CinemaApi.DTOs;

namespace CinemaApi.Validation;

/// <summary>
/// The movie proposal ID is greater than zero.
/// The email is not empty.
/// The trimmed email is no longer than 255 characters.
/// The email matches your EmailPattern.
/// </summary>
public class SubmitVoteRequestValidator
{
    private static readonly Regex EmailPattern = new(
        @"^[^\s]+@[^\s]+\.[^\s]+$",
        RegexOptions.Compiled);

    public static IReadOnlyList<string> Validate(
        SubmitVoteRequestDto request)
    {
        var errors = new List<string>();

        if (request.MovieProposalId <= 0)
        {
            errors.Add("Movie proposal ID must be greater than 0.");
        }

        if (string.IsNullOrWhiteSpace(request.StudentEmail))
        {
            errors.Add("Email address is required.");
        }
        else if (request.StudentEmail.Trim().Length > 255 ||
                 !EmailPattern.IsMatch(request.StudentEmail.Trim()))
        {
            errors.Add("Invalid email address format.");
        }

        return errors;
    }
}