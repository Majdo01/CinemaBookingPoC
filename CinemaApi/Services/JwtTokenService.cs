using System.Globalization;
using System.IdentityModel.Tokens.Jwt;
using System.Security.Claims;
using System.Text;
using CinemaApi.Options;
using Microsoft.IdentityModel.Tokens;

namespace CinemaApi.Services;

/// <summary>
/// Issues and validates the administrator JWT.
///
/// <para>The token is signed with HMAC-SHA256 and carries the administrator's
/// id, email and role, plus an expiry. Nothing else: no password, no hash and
/// no token of the Java service is ever placed in a claim.</para>
///
/// <para>The same token validation parameters are used by the API's JWT
/// bearer handler and by the tests, so what the tests verify is what the API
/// enforces.</para>
/// </summary>
public sealed class JwtTokenService : IJwtTokenService
{
    private readonly JwtOptions options;
    private readonly SigningCredentials credentials;
    private readonly JwtSecurityTokenHandler handler = new();

    public JwtTokenService(JwtOptions options)
    {
        this.options = options;
        credentials = new SigningCredentials(CreateKey(options), SecurityAlgorithms.HmacSha256);
    }

    public IssuedToken Issue(long adminId, string email, string role)
    {
        DateTime utcNow = DateTime.UtcNow;
        DateTime expiresUtc = utcNow.AddMinutes(options.ExpiryMinutes);

        // A token cannot become valid after it expires. A negative expiry (used
        // to produce an already-expired token in tests) therefore starts a
        // minute earlier instead of being rejected as an invalid token.
        DateTime notBeforeUtc = expiresUtc <= utcNow
            ? expiresUtc.AddMinutes(-1)
            : utcNow;

        DateTimeOffset expiresAt = new(expiresUtc);

        var claims = new[]
        {
            new Claim(JwtRegisteredClaimNames.Sub,
                adminId.ToString(CultureInfo.InvariantCulture)),
            new Claim(JwtRegisteredClaimNames.Email, email),
            // The standard "role" claim. The API maps it back to
            // ClaimTypes.Role, which is what [Authorize(Roles = "ADMIN")] reads.
            new Claim(AdminRoleClaimType, role),
            new Claim(JwtRegisteredClaimNames.Jti, Guid.NewGuid().ToString())
        };

        var token = new JwtSecurityToken(
            issuer: options.Issuer,
            audience: options.Audience,
            claims: claims,
            notBefore: notBeforeUtc,
            expires: expiresUtc,
            signingCredentials: credentials);

        return new IssuedToken(handler.WriteToken(token), expiresAt);
    }

    /// <summary>The claim name used for the role inside the token itself.</summary>
    public const string AdminRoleClaimType = "role";

    /// <summary>
    /// The rules the API applies to an incoming token: the signature, the
    /// issuer, the audience and the expiry must all be valid.
    /// </summary>
    public static TokenValidationParameters CreateValidationParameters(JwtOptions options) =>
        new()
        {
            ValidateIssuer = true,
            ValidIssuer = options.Issuer,
            ValidateAudience = true,
            ValidAudience = options.Audience,
            ValidateIssuerSigningKey = true,
            IssuerSigningKey = CreateKey(options),
            ValidateLifetime = true,
            RequireExpirationTime = true,
            RequireSignedTokens = true,
            // A token that expired a moment ago is still rejected; the small
            // skew only absorbs clock differences between processes.
            ClockSkew = TimeSpan.FromSeconds(30),
            NameClaimType = ClaimTypes.Email,
            RoleClaimType = ClaimTypes.Role
        };

    private static SymmetricSecurityKey CreateKey(JwtOptions options)
    {
        if (string.IsNullOrWhiteSpace(options.SigningKey))
        {
            throw new InvalidOperationException(
                "A JWT signing key is required before administrator tokens can be issued.");
        }

        return new SymmetricSecurityKey(Encoding.UTF8.GetBytes(options.SigningKey));
    }
}
