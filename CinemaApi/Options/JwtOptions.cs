namespace CinemaApi.Options;

/// <summary>
/// How administrator tokens are issued and validated. The values come from the
/// <c>Jwt</c> configuration section; the signing key is read from
/// <c>Jwt:SigningKey</c> or the <c>JWT_SIGNING_KEY</c> environment variable and
/// is never committed to the repository.
/// </summary>
public sealed class JwtOptions
{
    public const string SectionName = "Jwt";

    /// <summary>Name of the environment variable holding the signing key.</summary>
    public const string SigningKeyEnvironmentVariable = "JWT_SIGNING_KEY";

    /// <summary>HS256 needs a key of at least 256 bits.</summary>
    public const int MinimumSigningKeyLength = 32;

    public string Issuer { get; set; } = "CinemaApi";

    public string Audience { get; set; } = "CinemaClient";

    /// <summary>
    /// The HMAC-SHA256 signing key. Empty in appsettings.json on purpose: it
    /// must be supplied per environment, never committed.
    /// </summary>
    public string SigningKey { get; set; } = string.Empty;

    /// <summary>How long an issued administrator token stays valid.</summary>
    public int ExpiryMinutes { get; set; } = 60;
}
