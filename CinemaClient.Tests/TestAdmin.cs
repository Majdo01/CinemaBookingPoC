using CinemaClient.Services;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

/// <summary>
/// Registers a signed-in administrator for the pages that are behind
/// <c>RequireAdmin</c>. The token is the test value the stub API ignores; the
/// pages only need to see a session that has not expired.
/// </summary>
internal static class TestAdmin
{
    public const string Email = "admin@cinema.dk";

    public const string Token = "test-administrator-token";

    public static AdminSession CreateSignedInSession()
    {
        var session = new AdminSession();

        session.SignIn(Email, Token, DateTimeOffset.UtcNow.AddHours(1));

        return session;
    }

    public static void RegisterSignedInAdmin(IServiceCollection services)
    {
        services.AddSingleton(CreateSignedInSession());
        services.AddScoped<AdminApiClient>();
    }
}
