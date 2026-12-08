using System.Net;
using System.Text.Json;
using Bunit;
using CinemaClient.Components.Layout;
using CinemaClient.Components.Pages.Admin;
using CinemaClient.Services;
using Microsoft.AspNetCore.Components;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

/// <summary>
/// The administrator sign-in page: field validation, a rejected sign-in, a
/// successful sign-in (token kept, dashboard opened) and sign-out.
/// </summary>
public class AdminLoginTests : BunitContext
{
    private const string LoginJson =
        """
        {
          "email": "admin@cinema.dk",
          "role": "ADMIN",
          "token": "issued-token",
          "expiresAt": "2099-01-01T00:00:00+00:00"
        }
        """;

    private readonly StubHttpHandler handler = new();

    public AdminLoginTests()
    {
        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));

        // Signed out: the page itself is public so it can ask for credentials.
        Services.AddSingleton(new AdminSession());
        Services.AddScoped<AdminApiClient>();
    }

    private AdminSession Session => Services.GetRequiredService<AdminSession>();

    private NavigationManager Navigation =>
        Services.GetRequiredService<NavigationManager>();

    [Fact]
    public void EmptyFieldsAreReportedAndNothingIsSent()
    {
        IRenderedComponent<Login> cut = Render<Login>();

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Administrator email is required.", cut.Markup);
        Assert.Contains("Password is required.", cut.Markup);
        Assert.False(Session.IsSignedIn);
    }

    [Fact]
    public void AMalformedEmailIsRejectedBeforeTheApiIsCalled()
    {
        IRenderedComponent<Login> cut = Render<Login>();

        cut.Find("#email").Change("not-an-email");
        cut.Find("#password").Change("CorrectHorse1");
        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Enter a valid email address.", cut.Markup);
    }

    [Fact]
    public void AWrongPasswordShowsTheGenericErrorAndKeepsTheVisitorSignedOut()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Unauthorized,
            """{"error":"The email or the password is incorrect."}"""));

        string? target = null;
        Navigation.LocationChanged += (_, args) => target = args.Location;

        IRenderedComponent<Login> cut = Render<Login>();

        cut.Find("#email").Change("admin@cinema.dk");
        cut.Find("#password").Change("WrongPassword1");
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count > 0);

        Assert.Contains(
            "The email or the password is incorrect.",
            cut.Find(".alert-danger").TextContent);

        Assert.False(Session.IsSignedIn);
        Assert.Null(target);
    }

    [Fact]
    public void AnUnknownEmailIsAnsweredWithTheSameError()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Unauthorized,
            """{"error":"The email or the password is incorrect."}"""));

        IRenderedComponent<Login> cut = Render<Login>();

        cut.Find("#email").Change("nobody@cinema.dk");
        cut.Find("#password").Change("CorrectHorse1");
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count > 0);

        // The same text as a wrong password: the page never learns whether the
        // address exists.
        Assert.Contains(
            "The email or the password is incorrect.",
            cut.Find(".alert-danger").TextContent);
        Assert.False(Session.IsSignedIn);
    }

    [Fact]
    public void ASuccessfulSignInKeepsTheTokenAndOpensTheDashboard()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, LoginJson));

        string? target = null;
        Navigation.LocationChanged += (_, args) => target = args.Location;

        IRenderedComponent<Login> cut = Render<Login>();

        cut.Find("#email").Change("admin@cinema.dk");
        cut.Find("#password").Change("CorrectHorse1");
        cut.Find("form").Submit();

        cut.WaitForState(() => Session.IsSignedIn);

        Assert.Equal("issued-token", Session.Token);
        Assert.Equal("admin@cinema.dk", Session.Email);

        // The expiry from the API is kept, so the session can be checked.
        Assert.Equal(
            new DateTimeOffset(2099, 1, 1, 0, 0, 0, TimeSpan.Zero),
            Session.ExpiresAt);

        // The credential is sent once, to the login endpoint.
        (HttpMethod method, string path, string? body) = Assert.Single(handler.Requests);
        Assert.Equal(HttpMethod.Post, method);
        Assert.Equal("/api/auth/login", path);

        using JsonDocument json = JsonDocument.Parse(body!);
        Assert.Equal("admin@cinema.dk", json.RootElement.GetProperty("email").GetString());
        Assert.Equal("CorrectHorse1", json.RootElement.GetProperty("password").GetString());

        // And the visitor lands on the dashboard (bUnit resolves the address).
        Assert.Equal("http://localhost/admin", target);
    }

    [Fact]
    public void ASignInAnswerWithoutATokenIsNotTreatedAsSuccess()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, """{"email":"admin@cinema.dk"}"""));

        IRenderedComponent<Login> cut = Render<Login>();

        cut.Find("#email").Change("admin@cinema.dk");
        cut.Find("#password").Change("CorrectHorse1");
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count > 0);

        Assert.False(Session.IsSignedIn);
        Assert.Contains("could not be read", cut.Find(".alert-danger").TextContent);
    }

    [Fact]
    public void AnUnavailableApiShowsAFriendlyMessage()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.ServiceUnavailable,
            """{"error":"The Cinema application server is unavailable."}"""));

        IRenderedComponent<Login> cut = Render<Login>();

        cut.Find("#email").Change("admin@cinema.dk");
        cut.Find("#password").Change("CorrectHorse1");
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count > 0);

        Assert.Contains("data server is unavailable", cut.Find(".alert-danger").TextContent);
        Assert.False(Session.IsSignedIn);
    }

    [Fact]
    public void LoggingOutClearsTheToken()
    {
        Session.SignIn(
            "admin@cinema.dk",
            "issued-token",
            DateTimeOffset.UtcNow.AddHours(1));

        IRenderedComponent<Login> cut = Render<Login>();

        cut.FindAll("button")
            .First(button => button.TextContent.Contains("Log out"))
            .Click();

        Assert.False(Session.IsSignedIn);
        Assert.Null(Session.Token);
        Assert.Null(Session.Email);
        Assert.Contains("You have been signed out.", cut.Markup);
    }

    [Fact]
    public void AnExpiredSessionIsNotSignedIn()
    {
        Session.SignIn(
            "admin@cinema.dk",
            "issued-token",
            DateTimeOffset.UtcNow.AddMinutes(-1));

        Assert.False(Session.IsSignedIn);
    }

    [Fact]
    public void TheNavigationShowsAdministratorLinksOnlyAfterSigningIn()
    {
        IRenderedComponent<NavMenu> cut = Render<NavMenu>();

        Assert.Contains("Administrator Login", cut.Markup);
        Assert.DoesNotContain("Create Screening", cut.Markup);
        Assert.DoesNotContain("Dashboard", cut.Markup);

        cut.InvokeAsync(() => Session.SignIn(
            "admin@cinema.dk",
            "issued-token",
            DateTimeOffset.UtcNow.AddHours(1)));

        cut.WaitForState(() => cut.Markup.Contains("Create Screening"));

        Assert.Contains("Dashboard", cut.Markup);
        Assert.DoesNotContain("Administrator Login", cut.Markup);

        // The student pages stay in the navigation.
        Assert.Contains("Vote for Movie Proposals", cut.Markup);
        Assert.Contains("Cancel Reservation", cut.Markup);
    }
}
