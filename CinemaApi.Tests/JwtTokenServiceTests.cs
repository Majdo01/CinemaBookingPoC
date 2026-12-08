using System.IdentityModel.Tokens.Jwt;
using CinemaApi.Options;
using CinemaApi.Services;
using Microsoft.IdentityModel.Tokens;

namespace CinemaApi.Tests;

/// <summary>
/// The administrator token: what it contains, that the API's own validation
/// parameters accept it, and that expired, tampered or foreign-signed tokens
/// are rejected.
/// </summary>
public class JwtTokenServiceTests
{
    private const string SigningKey =
        "unit-test-signing-key-0123456789-0123456789";

    private static JwtOptions Options(
        string key = SigningKey,
        int expiryMinutes = 60,
        string audience = "CinemaClient") =>
        new()
        {
            SigningKey = key,
            ExpiryMinutes = expiryMinutes,
            Audience = audience
        };

    private static JwtTokenService CreateService(JwtOptions options) => new(options);

    private static void Validate(string token, JwtOptions options)
    {
        new JwtSecurityTokenHandler().ValidateToken(
            token,
            JwtTokenService.CreateValidationParameters(options),
            out _);
    }

    [Fact]
    public void AnIssuedTokenCarriesTheAdministratorIdentityAndRole()
    {
        JwtOptions options = Options();
        IssuedToken issued = CreateService(options).Issue(7, "admin@cinema.dk", "ADMIN");

        JwtSecurityToken token = new JwtSecurityTokenHandler().ReadJwtToken(issued.Token);

        Assert.Contains(token.Claims, claim => claim.Type == "sub" && claim.Value == "7");

        Assert.Contains(
            token.Claims,
            claim => claim.Type == JwtTokenService.AdminRoleClaimType
                     && claim.Value == "ADMIN");

        Assert.Contains(
            token.Claims,
            claim => claim.Type == "email" && claim.Value == "admin@cinema.dk");

        Assert.Equal("CinemaApi", token.Issuer);
        Assert.Equal("CinemaClient", Assert.Single(token.Audiences));
        Assert.True(token.ValidTo > DateTime.UtcNow);
    }

    [Fact]
    public void AnIssuedTokenNamesTheExpiryItReturns()
    {
        JwtOptions options = Options();
        IssuedToken issued = CreateService(options).Issue(1, "admin@cinema.dk", "ADMIN");

        JwtSecurityToken token = new JwtSecurityTokenHandler().ReadJwtToken(issued.Token);

        Assert.Equal(
            issued.ExpiresAt.UtcDateTime,
            token.ValidTo,
            TimeSpan.FromSeconds(1));
    }

    [Fact]
    public void TheApiValidationAcceptsAnIssuedToken()
    {
        JwtOptions options = Options();
        IssuedToken issued = CreateService(options).Issue(7, "admin@cinema.dk", "ADMIN");

        Validate(issued.Token, options);

        var principal = new JwtSecurityTokenHandler().ValidateToken(
            issued.Token,
            JwtTokenService.CreateValidationParameters(options),
            out _);

        Assert.True(principal.IsInRole("ADMIN"));
    }

    [Fact]
    public void AnExpiredTokenIsRejected()
    {
        JwtOptions options = Options(expiryMinutes: -5);
        IssuedToken issued = CreateService(options).Issue(7, "admin@cinema.dk", "ADMIN");

        SecurityTokenException error = Assert.ThrowsAny<SecurityTokenException>(
            () => Validate(issued.Token, options));

        Assert.Contains("expired", error.Message, StringComparison.OrdinalIgnoreCase);
    }

    [Fact]
    public void ATamperedTokenIsRejected()
    {
        JwtOptions options = Options();
        string token = CreateService(options).Issue(7, "admin@cinema.dk", "ADMIN").Token;

        char last = token[^1];
        string tampered = token[..^1] + (last == 'A' ? 'B' : 'A');

        Assert.ThrowsAny<SecurityTokenException>(() => Validate(tampered, options));
    }

    [Fact]
    public void ATokenSignedWithAnotherKeyIsRejected()
    {
        JwtOptions issuingOptions = Options(
            key: "another-signing-key-0123456789-0123456789");
        string token = CreateService(issuingOptions)
            .Issue(7, "admin@cinema.dk", "ADMIN")
            .Token;

        Assert.ThrowsAny<SecurityTokenException>(() => Validate(token, Options()));
    }

    [Fact]
    public void ATokenForAnotherAudienceIsRejected()
    {
        JwtOptions issuingOptions = Options(audience: "SomeOtherClient");
        string token = CreateService(issuingOptions)
            .Issue(7, "admin@cinema.dk", "ADMIN")
            .Token;

        Assert.ThrowsAny<SecurityTokenException>(() => Validate(token, Options()));
    }

    [Fact]
    public void ASigningKeyIsRequiredBeforeATokenCanBeIssued()
    {
        // Failing when the service is built is better than issuing tokens a
        // 256-bit HMAC cannot sign, which would only surface on the first login.
        Assert.Throws<InvalidOperationException>(
            () => new JwtTokenService(Options(key: string.Empty)));
    }
}
