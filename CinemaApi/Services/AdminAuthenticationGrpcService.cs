using Cinema.Grpc;

namespace CinemaApi.Services;

/// <summary>
/// Thin wrapper around the generated gRPC client, in the same style as the
/// other gRPC wrappers in this project.
/// </summary>
public class AdminAuthenticationGrpcService : IAdminAuthenticationService
{
    private static readonly TimeSpan CallTimeout = TimeSpan.FromSeconds(10);

    private readonly AdminAuthenticationService.AdminAuthenticationServiceClient client;

    public AdminAuthenticationGrpcService(
        AdminAuthenticationService.AdminAuthenticationServiceClient client)
    {
        this.client = client;
    }

    public async Task<AdminLoginResponse> AuthenticateAsync(
        AdminLoginRequest request,
        CancellationToken cancellationToken = default)
    {
        return await client
            .AuthenticateAsync(
                request,
                deadline: DateTime.UtcNow.Add(CallTimeout),
                cancellationToken: cancellationToken)
            .ResponseAsync;
    }
}
