using System.Security.Cryptography;
using CinemaApi.Options;

namespace CinemaApi.Helpers;

/// <summary>
/// Resolves the key that signs administrator tokens.
///
/// <para>The key is read from <c>Jwt:SigningKey</c> (configuration, for example
/// user secrets) and then from the <c>JWT_SIGNING_KEY</c> environment variable.
/// It is never written in appsettings.json, so no repository contains a usable
/// signing key.</para>
///
/// <para>When neither is set, a random key is generated for this process. The
/// application still runs, but every token stops being valid when it restarts,
/// and the reason is logged once at startup. A deployment or CI environment
/// should always set <c>JWT_SIGNING_KEY</c>.</para>
/// </summary>
public static class JwtSigningKey
{
    public static string Resolve(IConfiguration configuration)
    {
        string? configured = configuration[$"{JwtOptions.SectionName}:SigningKey"];

        if (string.IsNullOrWhiteSpace(configured))
        {
            configured = Environment.GetEnvironmentVariable(
                JwtOptions.SigningKeyEnvironmentVariable);
        }

        if (string.IsNullOrWhiteSpace(configured))
        {
            return Convert.ToBase64String(RandomNumberGenerator.GetBytes(32));
        }

        if (configured.Length < JwtOptions.MinimumSigningKeyLength)
        {
            // Failing here is better than issuing tokens a 256-bit HMAC cannot
            // sign, which would only surface on the first login attempt.
            throw new InvalidOperationException(
                $"Jwt:SigningKey must be at least {JwtOptions.MinimumSigningKeyLength} " +
                "characters long (HMAC-SHA256 needs a 256-bit key). " +
                $"Set it, or set the {JwtOptions.SigningKeyEnvironmentVariable} environment variable.");
        }

        return configured;
    }

    /// <summary>True when no key was configured and a random one was generated.</summary>
    public static bool IsEphemeral(IConfiguration configuration) =>
        string.IsNullOrWhiteSpace(
            configuration[$"{JwtOptions.SectionName}:SigningKey"]) &&
        string.IsNullOrWhiteSpace(
            Environment.GetEnvironmentVariable(JwtOptions.SigningKeyEnvironmentVariable));
}
