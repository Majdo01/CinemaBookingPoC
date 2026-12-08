using Cinema.Grpc;
using CinemaApi.Services;

namespace CinemaApi.Tests;

/// <summary>
/// Stand-in for the administrator authentication gRPC service, so the tests
/// need neither a running Java server nor a database.
/// </summary>
internal sealed class FakeAdminAuthenticationService : IAdminAuthenticationService
{
    public Func<AdminLoginRequest, CancellationToken, Task<AdminLoginResponse>>? Handler
    {
        get;
        set;
    }

    public int Calls { get; private set; }

    public AdminLoginRequest? LastRequest { get; private set; }

    public Task<AdminLoginResponse> AuthenticateAsync(
        AdminLoginRequest request,
        CancellationToken cancellationToken = default)
    {
        Calls++;
        LastRequest = request;

        if (Handler is null)
        {
            throw new InvalidOperationException("No authenticate handler was configured.");
        }

        return Handler(request, cancellationToken);
    }
}
