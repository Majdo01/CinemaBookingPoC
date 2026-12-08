using Cinema.Grpc;

namespace CinemaApi.Services;

/// <summary>
/// Administrator credential check, forwarded to the Cinema application server
/// over gRPC.
/// </summary>
public interface IAdminAuthenticationService
{
    Task<AdminLoginResponse> AuthenticateAsync(
        AdminLoginRequest request,
        CancellationToken cancellationToken = default);
}
