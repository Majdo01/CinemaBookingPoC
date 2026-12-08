using System.IdentityModel.Tokens.Jwt;
using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using CinemaApi.DTOs;
using CinemaApi.Options;
using CinemaApi.Services;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

/// <summary>
/// POST api/auth/login: a successful sign-in answers with a signed JWT for an
/// ADMIN, a rejected one answers 401 with one generic message, and malformed
/// input never reaches the Cinema application server.
/// </summary>
public class AuthControllerTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static JwtOptions Options() =>
        new() { SigningKey = "unit-test-signing-key-0123456789-0123456789" };

    private static AuthController CreateController(
        IAdminAuthenticationService service,
        JwtOptions? options = null) =>
        new(
            service,
            new JwtTokenService(options ?? Options()),
            NullLogger<AuthController>.Instance);

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    private static FakeAdminAuthenticationService SuccessfulService() =>
        new()
        {
            Handler = (_, _) => Task.FromResult(new AdminLoginResponse
            {
                Success = true,
                Message = "Administrator authenticated.",
                AdminId = 7,
                Email = "admin@cinema.dk",
                Role = "ADMIN"
            })
        };

    private static RpcException Rejected() =>
        new(new Status(
            StatusCode.Unauthenticated,
            "The email or the password is incorrect."));

    [Fact]
    public async Task ValidCredentialsReturnASignedTokenForTheAdminRole()
    {
        var service = SuccessfulService();
        AuthController controller = CreateController(service);

        IActionResult result = await controller.Login(
            new AdminLoginRequestDto("admin@cinema.dk", "CorrectHorse1"),
            CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, ok.StatusCode);

        JsonElement body = Serialize(ok.Value);
        Assert.Equal("admin@cinema.dk", body.GetProperty("email").GetString());
        Assert.Equal("ADMIN", body.GetProperty("role").GetString());

        string token = body.GetProperty("token").GetString()!;
        Assert.False(string.IsNullOrWhiteSpace(token));

        // The token really carries the administrator's identity and role.
        JwtSecurityToken jwt = new JwtSecurityTokenHandler().ReadJwtToken(token);
        Assert.Contains(
            jwt.Claims,
            claim => claim.Type == JwtTokenService.AdminRoleClaimType
                     && claim.Value == "ADMIN");
        Assert.Contains(jwt.Claims, claim => claim.Type == "sub" && claim.Value == "7");
        Assert.Contains(
            jwt.Claims,
            claim => claim.Type == "email" && claim.Value == "admin@cinema.dk");

        Assert.True(
            DateTimeOffset.TryParse(
                body.GetProperty("expiresAt").GetString(),
                out DateTimeOffset expiresAt));
        Assert.True(expiresAt > DateTimeOffset.UtcNow);

        // The password is forwarded and nothing sensitive comes back.
        Assert.Equal("admin@cinema.dk", service.LastRequest!.Email);
        Assert.Equal("CorrectHorse1", service.LastRequest.Password);

        string serialized = JsonSerializer.Serialize(ok.Value, CamelCaseJson);
        Assert.DoesNotContain("password", serialized, StringComparison.OrdinalIgnoreCase);
        Assert.DoesNotContain("hash", serialized, StringComparison.OrdinalIgnoreCase);
        Assert.DoesNotContain("CorrectHorse1", serialized);
    }

    [Fact]
    public async Task AWrongPasswordIsAnsweredWith401AndNoToken()
    {
        var service = new FakeAdminAuthenticationService
        {
            Handler = (_, _) => throw Rejected()
        };
        AuthController controller = CreateController(service);

        IActionResult result = await controller.Login(
            new AdminLoginRequestDto("admin@cinema.dk", "WrongPassword1"),
            CancellationToken.None);

        var unauthorized = Assert.IsType<UnauthorizedObjectResult>(result);
        Assert.Equal(401, unauthorized.StatusCode);

        JsonElement body = Serialize(unauthorized.Value);
        Assert.Equal(
            AuthController.InvalidCredentialsMessage,
            body.GetProperty("error").GetString());
        Assert.False(body.TryGetProperty("token", out _));
    }

    [Fact]
    public async Task AnUnknownEmailIsAnsweredExactlyLikeAWrongPassword()
    {
        var service = new FakeAdminAuthenticationService
        {
            // The Java service cannot tell them apart either, and neither can
            // this API: the answer is the same status and the same body.
            Handler = (_, _) => throw Rejected()
        };
        AuthController controller = CreateController(service);

        IActionResult result = await controller.Login(
            new AdminLoginRequestDto("nobody@cinema.dk", "CorrectHorse1"),
            CancellationToken.None);

        var unauthorized = Assert.IsType<UnauthorizedObjectResult>(result);
        Assert.Equal(
            JsonSerializer.Serialize(Serialize(unauthorized.Value), CamelCaseJson),
            JsonSerializer.Serialize(
                new { error = AuthController.InvalidCredentialsMessage },
                CamelCaseJson));
    }

    [Fact]
    public async Task ASuccessfulAnswerWithoutTheAdminRoleIsRejected()
    {
        var service = new FakeAdminAuthenticationService
        {
            Handler = (_, _) => Task.FromResult(new AdminLoginResponse
            {
                Success = true,
                AdminId = 7,
                Email = "admin@cinema.dk",
                Role = "STUDENT"
            })
        };
        AuthController controller = CreateController(service);

        IActionResult result = await controller.Login(
            new AdminLoginRequestDto("admin@cinema.dk", "CorrectHorse1"),
            CancellationToken.None);

        Assert.IsType<UnauthorizedObjectResult>(result);
    }

    [Theory]
    [InlineData("", "CorrectHorse1")]
    [InlineData("   ", "CorrectHorse1")]
    [InlineData("not-an-email", "CorrectHorse1")]
    [InlineData("@cinema.dk", "CorrectHorse1")]
    [InlineData("admin@cinema.dk", "")]
    public async Task MalformedRequestsReturn400WithoutCallingTheServer(
        string email,
        string password)
    {
        var service = SuccessfulService();
        AuthController controller = CreateController(service);

        IActionResult result = await controller.Login(
            new AdminLoginRequestDto(email, password),
            CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.Calls);

        // The password never appears in the error.
        string serialized = JsonSerializer.Serialize(badRequest.Value, CamelCaseJson);
        Assert.DoesNotContain("CorrectHorse1", serialized);
    }

    [Fact]
    public async Task AMissingBodyReturns400()
    {
        var service = SuccessfulService();
        AuthController controller = CreateController(service);

        IActionResult result = await controller.Login(null, CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.Calls);
    }

    [Fact]
    public async Task AnUnavailableCinemaServerReturns503()
    {
        var service = new FakeAdminAuthenticationService
        {
            Handler = (_, _) => throw new RpcException(
                new Status(StatusCode.Unavailable, "Error connecting to subchannel."))
        };
        AuthController controller = CreateController(service);

        IActionResult result = await controller.Login(
            new AdminLoginRequestDto("admin@cinema.dk", "CorrectHorse1"),
            CancellationToken.None);

        var unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
    }
}
