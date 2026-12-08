using Cinema.Grpc;
using CinemaApi.DTOs;
using CinemaApi.Helpers;
using CinemaApi.Services;
using CinemaApi.Validation;
using Grpc.Core;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using GrpcStatusCode = Grpc.Core.StatusCode;

namespace CinemaApi.Controllers;

/// <summary>
/// Administrator sign-in.
///
/// <para>This is the only endpoint of the API that accepts a password. It
/// checks the credentials through the Java service and answers with a signed
/// JWT carrying the administrator's id, email and ADMIN role. The responses
/// never contain the password, the password hash or the stored account.</para>
///
/// <para>Students never call this endpoint: their reservation and voting
/// workflows stay anonymous.</para>
/// </summary>
[ApiController]
[Route("api/auth")]
public class AuthController : ControllerBase
{
    /// <summary>The one message returned for a rejected sign-in.</summary>
    public const string InvalidCredentialsMessage =
        "The email or the password is incorrect.";

    private readonly IAdminAuthenticationService authService;
    private readonly IJwtTokenService tokenService;
    private readonly ILogger<AuthController> logger;

    public AuthController(
        IAdminAuthenticationService authService,
        IJwtTokenService tokenService,
        ILogger<AuthController> logger)
    {
        this.authService = authService;
        this.tokenService = tokenService;
        this.logger = logger;
    }

    [HttpPost("login")]
    [AllowAnonymous]
    public async Task<IActionResult> Login(
        [FromBody] AdminLoginRequestDto? request,
        CancellationToken cancellationToken)
    {
        IReadOnlyList<string> validationErrors =
            AdminLoginRequestValidator.Validate(request);

        if (validationErrors.Count > 0)
        {
            return GrpcErrorHandler.Error(
                StatusCodes.Status400BadRequest,
                string.Join(" ", validationErrors));
        }

        try
        {
            var response = await authService.AuthenticateAsync(
                new AdminLoginRequest
                {
                    Email = request!.Email.Trim(),
                    Password = request.Password
                },
                cancellationToken);

            if (!response.Success ||
                string.IsNullOrWhiteSpace(response.Email) ||
                !string.Equals(
                    response.Role, AdminRoles.Admin, StringComparison.Ordinal))
            {
                return Unauthorized(new { error = InvalidCredentialsMessage });
            }

            IssuedToken issued = tokenService.Issue(
                response.AdminId, response.Email, response.Role);

            // Only what the client needs. No hash, no stored account, no
            // password.
            return Ok(new
            {
                email = response.Email,
                role = response.Role,
                token = issued.Token,
                expiresAt = issued.ExpiresAt
            });
        }
        catch (RpcException exception)
            when (exception.StatusCode == GrpcStatusCode.Unauthenticated)
        {
            // An unknown email and a wrong password both arrive here, so both
            // are answered identically.
            logger.LogInformation(
                "An administrator sign-in was rejected: {Detail}",
                exception.Status.Detail);

            return Unauthorized(new { error = InvalidCredentialsMessage });
        }
        catch (RpcException exception)
        {
            return GrpcErrorHandler.GrpcFailure(
                exception, logger, "signing in an administrator");
        }
    }
}
