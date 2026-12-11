using System.Net;
using System.Text.Json;
using Bunit;
using CinemaClient.Components.Pages.Admin;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

public class CreateMovieProposalsTests : BunitContext
{
    private const string ScreeningsJson =
        """
        [
          {"id":5,"movieId":1,"movieTitle":"Dune: Part Two","startTime":"2030-06-15T19:30:00","room":"Auditorium 2"},
          {"id":6,"movieId":2,"movieTitle":"Oppenheimer","startTime":"2030-06-15T22:00:00","room":"Auditorium 2"}
        ]
        """;

    private const string MoviesJson =
        """
        [
          {"id":1,"title":"Dune: Part Two"},
          {"id":2,"title":"Oppenheimer"},
          {"id":3,"title":"Perfect Days"},
          {"id":4,"title":"The Grand Budapest Hotel"}
        ]
        """;

    private const string PublishedSessionJson =
        """
        {
          "id":3,
          "screeningId":5,
          "startTime":"2030-06-15T19:30:00",
          "room":"Auditorium 2",
          "status":"OPEN",
          "proposals":[
            {"id":100,"movieId":1,"movieTitle":"Dune: Part Two","description":"Paul and the Fremen."},
            {"id":101,"movieId":2,"movieTitle":"Oppenheimer","description":"The making of the bomb."},
            {"id":102,"movieId":3,"movieTitle":"Perfect Days","description":"A Tokyo toilet cleaner."}
          ]
        }
        """;

    private readonly StubHttpHandler handler = new();

    public CreateMovieProposalsTests()
    {
        handler.ScreeningsJson = ScreeningsJson;
        handler.MoviesJson = MoviesJson;

        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));

        TestAdmin.RegisterSignedInAdmin(Services);
    }

    [Fact]
    public void FormShowsTheScreeningsAndTheCatalogueMoviesInThreeProposals()
    {
        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        // Two screenings plus the placeholder option.
        Assert.Equal(3, cut.FindAll("#screening option").Count);
        Assert.Equal(3, cut.FindAll("fieldset").Count);

        // Every proposal offers the placeholder plus the four catalogue movies.
        Assert.Equal(5, cut.FindAll("#movie-0 option").Count);
        Assert.Equal(5, cut.FindAll("#movie-2 option").Count);

        string options = cut.Find("#movie-0").TextContent;
        Assert.Contains("Dune: Part Two", options);
        Assert.Contains("Oppenheimer", options);
        Assert.Contains("Perfect Days", options);
        Assert.Contains("The Grand Budapest Hotel", options);

        // There is no free-text movie title field any more.
        Assert.Empty(cut.FindAll("#title-0"));
    }

    [Fact]
    public void PublishingThreeCatalogueMoviesShowsTheSavedSessionAndAllProposals()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, PublishedSessionJson));

        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposals(cut);
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-success").Count == 1);

        Assert.Equal(1, handler.PostCount);

        (HttpMethod _, string path, string? body) = handler.Requests
            .Single(request => request.Method == HttpMethod.Post);

        Assert.Equal("/api/voting-sessions", path);

        using JsonDocument json = JsonDocument.Parse(body!);
        Assert.Equal(5, json.RootElement.GetProperty("screeningId").GetInt64());

        JsonElement proposals = json.RootElement.GetProperty("proposals");
        Assert.Equal(3, proposals.GetArrayLength());
        Assert.Equal(1, proposals[0].GetProperty("movieId").GetInt64());
        Assert.Equal("Paul and the Fremen.", proposals[0].GetProperty("description").GetString());
        Assert.Equal(2, proposals[1].GetProperty("movieId").GetInt64());
        Assert.Equal(3, proposals[2].GetProperty("movieId").GetInt64());

        // Only the movie id is sent; titles come from the catalogue.
        Assert.False(proposals[0].TryGetProperty("movieTitle", out _));

        // The confirmation comes from the response, not from the form.
        string confirmation = cut.Find(".alert-success").TextContent;
        Assert.Contains("Sat 15 Jun", confirmation);
        Assert.Contains("19:30", confirmation);
        Assert.Contains("Auditorium 2", confirmation);
        Assert.Contains("Voting session #3", confirmation);

        Assert.Equal(3, cut.FindAll("tbody tr").Count);

        string table = cut.Find("tbody").TextContent;
        Assert.Contains("Dune: Part Two", table);
        Assert.Contains("Oppenheimer", table);
        Assert.Contains("Perfect Days", table);
        Assert.Contains("A Tokyo toilet cleaner.", table);
    }

    [Fact]
    public void PublishingWithAMissingMovieDoesNotCallTheApi()
    {
        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        cut.Find("#screening").Change("5");
        cut.Find("#movie-0").Change("1");
        cut.Find("#description-0").Change("Paul and the Fremen.");

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Proposal 2: choose a movie from the catalogue.", cut.Markup);
        Assert.Contains("Proposal 3: choose a movie from the catalogue.", cut.Markup);
    }

    [Fact]
    public void PublishingWithTheSameMovieTwiceDoesNotCallTheApi()
    {
        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        cut.Find("#screening").Change("5");
        cut.Find("#movie-0").Change("1");
        cut.Find("#description-0").Change("Paul and the Fremen.");
        cut.Find("#movie-1").Change("1");
        cut.Find("#description-1").Change("The making of the bomb.");
        cut.Find("#movie-2").Change("3");
        cut.Find("#description-2").Change("A Tokyo toilet cleaner.");

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains(
            "Each voting session must propose three different movies.",
            cut.Markup);
    }

    [Fact]
    public void AMovieChosenInOneProposalIsDisabledInTheOthers()
    {
        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        cut.Find("#movie-0").Change("1");

        // "Dune: Part Two" (value 1) is already used by proposal 1, so it is
        // disabled in both of the other proposals.
        Assert.True(cut.Find("#movie-1 option[value='1']").HasAttribute("disabled"));
        Assert.True(cut.Find("#movie-2 option[value='1']").HasAttribute("disabled"));

        // A movie nobody selected is still available.
        Assert.False(cut.Find("#movie-1 option[value='2']").HasAttribute("disabled"));
    }

    [Fact]
    public void PublishingWithAMissingDescriptionDoesNotCallTheApi()
    {
        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        cut.Find("#screening").Change("5");
        cut.Find("#movie-0").Change("1");

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Proposal 1: the description is required.", cut.Markup);
    }

    [Fact]
    public void PublishingWithoutAScreeningDoesNotCallTheApi()
    {
        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposalFields(cut);
        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Please choose the screening date and time", cut.Markup);
    }

    [Fact]
    public void PublishingWithADescriptionLongerThan255CharactersDoesNotCallTheApi()
    {
        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposals(cut);
        cut.Find("#description-0").Change(new string('A', 256));

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains(
            "Proposal 1: the description cannot exceed 255 characters.",
            cut.Markup);
    }

    [Fact]
    public async Task ASecondClickWhilePublishingCreatesOnlyOneSession()
    {
        var gate = new TaskCompletionSource<HttpResponseMessage>(
            TaskCreationOptions.RunContinuationsAsynchronously);
        handler.PostHandler = (_, _) => gate.Task;

        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposals(cut);

        var form = cut.Find("form");

        Task firstSubmit = Task.Run(() => form.Submit());
        Assert.True(
            SpinWait.SpinUntil(() => handler.PostCount >= 1, TimeSpan.FromSeconds(5)),
            "the first submit should have reached the API");

        form.Submit();

        Assert.Equal(1, handler.PostCount);

        gate.SetResult(StubHttpHandler.Json(HttpStatusCode.OK, PublishedSessionJson));
        await firstSubmit;

        Assert.Equal(1, handler.PostCount);
    }

    [Fact]
    public void ConflictShowsTheServerMessageAndNoSuccess()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Conflict,
            """{"error":"A voting session already exists for this screening."}"""));

        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposals(cut);
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count == 1);

        Assert.Contains(
            "A voting session already exists for this screening.",
            cut.Find(".alert-danger").TextContent);
        Assert.Empty(cut.FindAll(".alert-success"));
    }

    [Fact]
    public void UnknownScreeningShowsTheServerMessage()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.NotFound,
            """{"error":"Screening with id 5 does not exist."}"""));

        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposals(cut);
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count == 1);

        Assert.Contains(
            "Screening with id 5 does not exist.",
            cut.Find(".alert-danger").TextContent);
        Assert.Empty(cut.FindAll(".alert-success"));
    }

    [Fact]
    public void UnavailableServerShowsAFriendlyMessage()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.ServiceUnavailable,
            """{"error":"The Cinema application server is unavailable."}"""));

        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposals(cut);
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count == 1);

        Assert.Contains("unavailable", cut.Find(".alert-danger").TextContent);
    }

    [Fact]
    public void AConfirmationThatCannotBeReadIsNotShownAsSuccess()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, "null"));

        IRenderedComponent<CreateMovieProposals> cut = RenderPage();

        FillProposals(cut);
        cut.Find("form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count == 1);

        Assert.Empty(cut.FindAll(".alert-success"));
        Assert.Contains(
            "confirmation could not be read",
            cut.Find(".alert-danger").TextContent);
    }

    private IRenderedComponent<CreateMovieProposals> RenderPage()
    {
        IRenderedComponent<CreateMovieProposals> cut =
            Render<CreateMovieProposals>();

        cut.WaitForState(() => cut.FindAll("#screening option").Count > 1
                               && cut.FindAll("#movie-0 option").Count > 1);
        return cut;
    }

    private static void FillProposals(IRenderedComponent<CreateMovieProposals> cut)
    {
        cut.Find("#screening").Change("5");
        FillProposalFields(cut);
    }

    private static void FillProposalFields(IRenderedComponent<CreateMovieProposals> cut)
    {
        cut.Find("#movie-0").Change("1");
        cut.Find("#description-0").Change("Paul and the Fremen.");

        cut.Find("#movie-1").Change("2");
        cut.Find("#description-1").Change("The making of the bomb.");

        cut.Find("#movie-2").Change("3");
        cut.Find("#description-2").Change("A Tokyo toilet cleaner.");
    }
}
