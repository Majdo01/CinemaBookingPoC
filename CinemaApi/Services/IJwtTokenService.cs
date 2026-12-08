namespace CinemaApi.Services;

/// <summary>A signed administrator access token and the moment it expires.</summary>
public sealed record IssuedToken(string Token, DateTimeOffset ExpiresAt);

/// <summary>
/// Issues the signed JWT an administrator receives after a successful login.
/// </summary>
public interface IJwtTokenService
{
    IssuedToken Issue(long adminId, string email, string role);
}
