using System.Net;
using System.Text.Json;
using Bunit;
using CinemaClient.Components.Pages.Admin;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

public class CreateScreeningTests : BunitContext
{
    private const string MoviesJson =
        """
        [
          {"id":1,"title":"Dune: Part Two"},
          {"id":2,"title":"Oppenheimer"},
          {"id":3,"title":"Perfect Days"}
        ]
        """;

    private const string CreatedScreeningJson =
        """
        {
          "id":42,
          "movieId":1,
          "movieTitle":"Dune: Part Two",
          "startTime":"2030-06-15T21:00:00",
          "room":"Auditorium 2"
        }
        """;

    private readonly StubHttpHandler handler = new();

    public CreateScreeningTests()
    {
        handler.ScreeningsJson = "[]";
        handler.MoviesJson = MoviesJson;

        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));

        TestAdmin.RegisterSignedInAdmin(Services);
    }

    [Fact]
    public void FormOffersTheCatalogueMoviesAndFixesTheAuditorium()
    {
        IRenderedComponent<CreateScreening> cut = RenderPage();

        // Placeholder plus the three catalogue movies.
        Assert.Equal(4, cut.FindAll("#movie option").Count);
        Assert.Contains("Oppenheimer", cut.Find("#movie").TextContent);

        // The room cannot be chosen: it is shown as plain text.
        Assert.Empty(cut.FindAll("#room"));
        Assert.Contains("Auditorium 2", cut.Markup);
    }

    [Fact]
    public void CreatingAScreeningSendsTheMovieIdAndNoRoom()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.Created, CreatedScreeningJson));

        IRenderedComponent<CreateScreening> cut = RenderPage();

        cut.Find("#movie").Change("1");
        cut.Find("#date").Change("2030-06-15");
        cut.Find("#time").Change("21:00");

        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-success").Count == 1);

        Assert.Equal(1, handler.PostCount);

        (HttpMethod _, string path, string? body) = handler.Requests
            .Single(request => request.Method == HttpMethod.Post);

        Assert.Equal("/api/screenings", path);

        using JsonDocument json = JsonDocument.Parse(body!);
        Assert.Equal(1, json.RootElement.GetProperty("movieId").GetInt64());
        Assert.StartsWith("2030-06-15T21:00:00", json.RootElement.GetProperty("startTime").GetString());

        // The room is assigned by the API and the Java service.
        Assert.False(json.RootElement.TryGetProperty("room", out _));

        // The administrator's token travels with the request, on the server.
        Assert.Equal(TestAdmin.Token, handler.AuthorizationTokens.Last());

        string confirmation = cut.Find(".alert-success").TextContent;
        Assert.Contains("Dune: Part Two", confirmation);
        Assert.Contains("Auditorium 2", confirmation);
    }

    [Fact]
    public void CreatingAScreeningForATakenSlotShowsTheServerMessage()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(
                HttpStatusCode.Conflict,
                """{"error":"The selected time is already booked."}"""));

        IRenderedComponent<CreateScreening> cut = RenderPage();

        cut.Find("#movie").Change("1");
        cut.Find("#date").Change("2030-06-15");
        cut.Find("#time").Change("21:00");

        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count == 1);

        Assert.Contains(
            "The selected time is already booked.",
            cut.Find(".alert-danger").TextContent);
        Assert.Empty(cut.FindAll(".alert-success"));
    }

    [Fact]
    public void CreatingWithoutAMovieDoesNotCallTheApi()
    {
        IRenderedComponent<CreateScreening> cut = RenderPage();

        cut.Find("#date").Change("2030-06-15");
        cut.Find("#time").Change("21:00");

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Please choose a movie.", cut.Markup);
    }

    private IRenderedComponent<CreateScreening> RenderPage()
    {
        IRenderedComponent<CreateScreening> cut = Render<CreateScreening>();

        cut.WaitForState(() => cut.FindAll("#movie option").Count > 1);
        return cut;
    }
}
