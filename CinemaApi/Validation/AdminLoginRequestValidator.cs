using CinemaApi.DTOs;

namespace CinemaApi.Validation;

/// <summary>
/// Validates an administrator login request before it is forwarded over gRPC.
///
/// <para>The messages describe what is missing; they never repeat the submitted
/// values, so a password cannot end up in an error response or a log.</para>
/// </summary>
public static class AdminLoginRequestValidator
{
    private const int MaxEmailLength = 255;
    private const int MaxPasswordLength = 200;

    public static IReadOnlyList<string> Validate(AdminLoginRequestDto? request)
    {
        var errors = new List<string>();

        if (request is null)
        {
            errors.Add("A request body is required.");
            return errors;
        }

        if (string.IsNullOrWhiteSpace(request.Email))
        {
            errors.Add("email is required.");
        }
        else if (request.Email.Trim().Length > MaxEmailLength ||
                 !request.Email.Trim().Contains('@') ||
                 request.Email.Trim().StartsWith('@') ||
                 request.Email.Trim().EndsWith('@'))
        {
            errors.Add("email must be a valid email address.");
        }

        if (string.IsNullOrEmpty(request.Password))
        {
            errors.Add("password is required.");
        }
        else if (request.Password.Length > MaxPasswordLength)
        {
            errors.Add($"password must be at most {MaxPasswordLength} characters.");
        }

        return errors;
    }
}
