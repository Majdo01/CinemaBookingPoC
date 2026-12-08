using Bunit;
using CinemaClient.Components.Pages.Admin;
using CinemaClient.Services;
using Microsoft.AspNetCore.Components;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

/// <summary>
/// Route protection: an anonymous visitor who opens an administrator page
/// directly is sent to the sign-in page, and a signed-in administrator sees
/// the page and the dashboard.
/// </summary>
public class AdminGuardTests : BunitContext
{
    private readonly StubHttpHandler handler = new();

    public AdminGuardTests()
    {
        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));
        Services.AddSingleton(new AdminSession());
        Services.AddScoped<AdminApiClient>();
    }

    private AdminSession Session => Services.GetRequiredService<AdminSession>();

    private NavigationManager Navigation =>
        Services.GetRequiredService<NavigationManager>();

    [Fact]
    public void AnAnonymousVisitorIsRedirectedToTheLoginPageWithAReturnUrl()
    {
        // The visitor typed the administrator URL directly.
        Navigation.NavigateTo("admin/screenings/create");

        string? target = null;
        Navigation.LocationChanged += (_, args) => target = args.Location;

        IRenderedComponent<CreateScreening> cut = Render<CreateScreening>();

        // bUnit resolves the navigation against the base address.
        Assert.Equal(
            "http://localhost/admin/login?returnUrl=admin%2Fscreenings%2Fcreate",
            target);

        // None of the administrator page was rendered.
        Assert.Empty(cut.FindAll("#movie"));
        Assert.Contains("You must sign in as an administrator", cut.Markup);
    }

    [Fact]
    public void TheAdministratorDashboardRequiresASignIn()
    {
        string? target = null;
        Navigation.LocationChanged += (_, args) => target = args.Location;

        IRenderedComponent<Dashboard> cut = Render<Dashboard>();

        Assert.Equal("http://localhost/admin/login", target);
        Assert.DoesNotContain("Administrator dashboard", cut.Markup);
    }

    [Fact]
    public void ASignedInAdministratorSeesTheDashboard()
    {
        Session.SignIn(
            "admin@cinema.dk",
            "issued-token",
            DateTimeOffset.UtcNow.AddHours(1));

        IRenderedComponent<Dashboard> cut = Render<Dashboard>();

        Assert.Contains("Administrator dashboard", cut.Markup);
        Assert.Contains("Signed in as admin@cinema.dk", cut.Markup);

        // The dashboard links to the management pages.
        Assert.Single(cut.FindAll("a[href='admin/screenings/create']"));
        Assert.Single(cut.FindAll("a[href='admin/voting-results']"));
        Assert.Single(cut.FindAll("a[href='admin/reservations']"));
    }

    [Fact]
    public void SigningOutHidesTheAdministratorPageAgain()
    {
        Session.SignIn(
            "admin@cinema.dk",
            "issued-token",
            DateTimeOffset.UtcNow.AddHours(1));

        IRenderedComponent<Dashboard> cut = Render<Dashboard>();

        Assert.Contains("Administrator dashboard", cut.Markup);

        cut.InvokeAsync(() => Session.SignOut());

        cut.WaitForState(() => !cut.Markup.Contains("Administrator dashboard"));
        Assert.Contains("You must sign in as an administrator", cut.Markup);
    }
}
