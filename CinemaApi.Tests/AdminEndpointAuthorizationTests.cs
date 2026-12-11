using System.Net;
using System.Net.Http.Headers;
using System.Net.Http.Json;
using CinemaApi.Options;
using CinemaApi.Services;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;

namespace CinemaApi.Tests;

/// <summary>
/// The real API pipeline, hosted in memory: an anonymous request to an
/// administrator endpoint is answered 401, an authenticated token without the
/// ADMIN role is answered 403, and an administrator's token gets through to the
/// endpoint itself.
/// </summary>
public class AdminEndpointAuthorizationTests : IClassFixture<AdminEndpointAuthorizationTests.ApiFactory>
{
    private const string SigningKey =
        "integration-test-signing-key-0123456789-0123456789";

    private readonly ApiFactory factory;

    public AdminEndpointAuthorizationTests(ApiFactory factory)
    {
        this.factory = factory;
    }

    /// <summary>
    /// The API is started with a fixed signing key so a test can mint a token
    /// for a role other than ADMIN. No Java server is involved: every request
    /// below is rejected (or accepted) before a gRPC call could be made.
    /// </summary>
    public sealed class ApiFactory : WebApplicationFactory<Program>
    {
        protected override void ConfigureWebHost(IWebHostBuilder builder)
        {
            // There is no solution file next to the projects, so the content
            // root is given explicitly; the API needs no content files to start.
            builder.UseContentRoot(AppContext.BaseDirectory);
            builder.UseSetting("Jwt:SigningKey", SigningKey);
            builder.UseEnvironment("Development");
        }
    }

    private static string TokenFor(string role, int expiryMinutes = 60) =>
        new JwtTokenService(new JwtOptions
        {
            SigningKey = SigningKey,
            ExpiryMinutes = expiryMinutes
        }).Issue(1, "user@cinema.dk", role).Token;

    /// <summary>
    /// A fresh client per test, so a bearer header cannot leak from one test
    /// into another.
    /// </summary>
    private HttpClient AdministratorClient(string? token = null)
    {
        HttpClient client = factory.CreateClient();

        if (token is not null)
        {
            client.DefaultRequestHeaders.Authorization =
                new AuthenticationHeaderValue("Bearer", token);
        }

        return client;
    }

    [Fact]
    public async Task CreatingAScreeningWithoutATokenReturns401()
    {
        HttpClient client = AdministratorClient();

        HttpResponseMessage response = await client.PostAsJsonAsync(
            "/api/screenings",
            new { movieId = 1, startTime = "2030-06-15T21:00:00" });

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task UpdatingAScreeningWithoutATokenReturns401()
    {
        HttpClient client = AdministratorClient();

        HttpResponseMessage response = await client.PutAsJsonAsync(
            "/api/screenings/1",
            new { movieId = 1, startTime = "2030-06-15T21:00:00" });

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task CancellingAScreeningWithoutATokenReturns401()
    {
        HttpClient client = AdministratorClient();

        HttpResponseMessage response = await client.DeleteAsync("/api/screenings/1");

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task AStudentTokenCannotUpdateAScreening()
    {
        HttpClient client = AdministratorClient(TokenFor("STUDENT"));

        HttpResponseMessage response = await client.PutAsJsonAsync(
            "/api/screenings/1",
            new { movieId = 1, startTime = "2030-06-15T21:00:00" });

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task AStudentTokenCannotCancelAScreening()
    {
        HttpClient client = AdministratorClient(TokenFor("STUDENT"));

        HttpResponseMessage response = await client.DeleteAsync("/api/screenings/1");

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task AnAdministratorsTokenPassesAuthorizationForAnUpdate()
    {
        HttpClient client = AdministratorClient(TokenFor("ADMIN"));

        // The empty body fails validation before any gRPC call, so a 400
        // proves the token was accepted and the ADMIN role matched.
        HttpResponseMessage response = await client.PutAsJsonAsync(
            "/api/screenings/1",
            new { });

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
    }

    [Fact]
    public async Task AnAdministratorsTokenPassesAuthorizationForACancellation()
    {
        HttpClient client = AdministratorClient(TokenFor("ADMIN"));

        // Screening id 0 is rejected before any gRPC call, so a 400 proves the
        // token was accepted and the ADMIN role matched.
        HttpResponseMessage response = await client.DeleteAsync("/api/screenings/0");

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
    }

    [Fact]
    public async Task PublishingMovieProposalsWithoutATokenReturns401()
    {
        HttpClient client = AdministratorClient();

        HttpResponseMessage response = await client.PostAsJsonAsync(
            "/api/voting-sessions",
            new { screeningId = 1, proposals = Array.Empty<object>() });

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task ReadingTheAdministrativeReservationListWithoutATokenReturns401()
    {
        HttpClient client = AdministratorClient();

        HttpResponseMessage response =
            await client.GetAsync("/api/admin/screenings/1/reservations");

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task AnAuthenticatedTokenWithoutTheAdminRoleReturns403()
    {
        HttpClient client = AdministratorClient(TokenFor("STUDENT"));

        HttpResponseMessage response = await client.PostAsJsonAsync(
            "/api/screenings",
            new { movieId = 1, startTime = "2030-06-15T21:00:00" });

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task AnAnonymousStudentCannotReadTheAdministrativeReservationList()
    {
        // The same holds for the other administrative endpoint, which is what
        // the administrator pages call.
        HttpClient client = AdministratorClient(TokenFor("STUDENT"));

        HttpResponseMessage response =
            await client.GetAsync("/api/admin/screenings/1/reservations");

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task AnExpiredTokenReturns401()
    {
        HttpClient client = AdministratorClient(TokenFor("ADMIN", expiryMinutes: -5));

        HttpResponseMessage response = await client.PostAsJsonAsync(
            "/api/screenings",
            new { movieId = 1, startTime = "2030-06-15T21:00:00" });

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task AnAdministratorsTokenPassesAuthorization()
    {
        HttpClient client = AdministratorClient(TokenFor("ADMIN"));

        // An empty body reaches the action, which answers 400. Anything but
        // 401/403 proves the token was accepted and the role matched.
        HttpResponseMessage response = await client.PostAsJsonAsync(
            "/api/screenings",
            new { });

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
    }

    [Fact]
    public async Task TheStudentEndpointsStayOpenWithoutAToken()
    {
        HttpClient client = AdministratorClient();

        // The root endpoint is anonymous and does not call the Java server, so
        // it proves the pipeline does not require a token by default.
        HttpResponseMessage response = await client.GetAsync("/");

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }

    [Fact]
    public async Task ClosingAVotingSessionWithoutATokenReturns401()
    {
        HttpClient client = AdministratorClient();

        HttpResponseMessage response =
            await client.PostAsync("/api/voting-sessions/1/close", content: null);

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task AStudentTokenCannotCloseAVotingSession()
    {
        HttpClient client = AdministratorClient(TokenFor("STUDENT"));

        HttpResponseMessage response =
            await client.PostAsync("/api/voting-sessions/1/close", content: null);

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task AnAdministratorsTokenPassesAuthorizationForClosingAVotingSession()
    {
        HttpClient client = AdministratorClient(TokenFor("ADMIN"));

        // Session id 0 is rejected before any gRPC call, so a 400 proves the
        // token was accepted and the ADMIN role matched.
        HttpResponseMessage response =
            await client.PostAsync("/api/voting-sessions/0/close", content: null);

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
    }

    [Fact]
    public async Task RemovingAMovieProposalWithoutATokenReturns401()
    {
        HttpClient client = AdministratorClient();

        HttpResponseMessage response =
            await client.DeleteAsync("/api/movie-proposals/1");

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task AStudentTokenCannotRemoveAMovieProposal()
    {
        HttpClient client = AdministratorClient(TokenFor("STUDENT"));

        HttpResponseMessage response =
            await client.DeleteAsync("/api/movie-proposals/1");

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task AnAdministratorsTokenPassesAuthorizationForRemovingAMovieProposal()
    {
        HttpClient client = AdministratorClient(TokenFor("ADMIN"));

        HttpResponseMessage response =
            await client.DeleteAsync("/api/movie-proposals/0");

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
    }
}
