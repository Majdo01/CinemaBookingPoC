using System.Net;
using System.Text.Json;
using Bunit;
using CinemaClient.Components.Pages.Student;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

public class VotingPageTests : BunitContext
{
    private const string SessionsJson =
        """
        [
          {
            "id":1,"screeningId":6,"startTime":"2030-06-15T19:30","room":"Auditorium 2","status":"OPEN",
            "proposals":[
              {"id":100,"movieId":1,"movieTitle":"Dune: Part Two","description":"Paul and the Fremen.","voteCount":0},
              {"id":101,"movieId":2,"movieTitle":"Oppenheimer","description":"The making of the bomb.","voteCount":0},
              {"id":102,"movieId":3,"movieTitle":"Perfect Days","description":"A Tokyo toilet cleaner.","voteCount":0}
            ]
          },
          {
            "id":2,"screeningId":7,"startTime":"2030-06-15T22:00","room":"Auditorium 2","status":"OPEN",
            "proposals":[
              {"id":200,"movieId":1,"movieTitle":"Dune: Part Two","description":"Evening slot A.","voteCount":0},
              {"id":201,"movieId":2,"movieTitle":"Oppenheimer","description":"Evening slot B.","voteCount":0},
              {"id":202,"movieId":3,"movieTitle":"Perfect Days","description":"Evening slot C.","voteCount":0}
            ]
          },
          {
            "id":3,"screeningId":8,"startTime":"2030-06-16T19:30","room":"Auditorium 2","status":"OPEN",
            "proposals":[
              {"id":300,"movieId":1,"movieTitle":"Dune: Part Two","description":"Next day A.","voteCount":0},
              {"id":301,"movieId":2,"movieTitle":"Oppenheimer","description":"Next day B.","voteCount":0},
              {"id":302,"movieId":3,"movieTitle":"Perfect Days","description":"Next day C.","voteCount":0}
            ]
          }
        ]
        """;

    private const string SuccessJson =
        """{"message":"Vote submitted successfully.","results":[]}""";

    private readonly StubHttpHandler handler = new();

    public VotingPageTests()
    {
        handler.VotingSessionsJson = SessionsJson;

        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));
    }

    [Fact]
    public void LoadsEverySessionFromTheRestoredRouteWithItsOwnRadioGroup()
    {
        IRenderedComponent<VoteForMovie> cut = RenderPage();

        var get = Assert.Single(handler.Requests);
        Assert.Equal(HttpMethod.Get, get.Method);
        Assert.Equal("/api/voting-sessions", get.Path);

        // One independent form per screening slot.
        Assert.Equal(3, cut.FindAll("form").Count);
        Assert.Single(cut.FindAll("#vote-1"));
        Assert.Single(cut.FindAll("#vote-2"));
        Assert.Single(cut.FindAll("#vote-3"));

        // Each group has its own name, so a choice in one slot does not clear
        // the choice in another.
        string firstGroup = cut.Find("#proposal-100").GetAttribute("name")!;
        string secondGroup = cut.Find("#proposal-200").GetAttribute("name")!;
        Assert.NotEqual(firstGroup, secondGroup);

        Assert.Contains("One vote per screening slot.", cut.Markup);
    }

    [Fact]
    public void VotingInOneSessionPostsToThatSessionAndKeepsTheOthersAvailable()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, SuccessJson));

        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#studentEmail").Input("student@example.com");
        cut.Find("#proposal-100").Change(true);
        cut.Find("#session-1 form").Submit();

        cut.WaitForState(() => cut.FindAll("#session-1 .alert-success").Count == 1);

        var post = Assert.Single(
            handler.Requests, request => request.Method == HttpMethod.Post);

        Assert.Equal("/api/voting-sessions/1/votes", post.Path);

        using JsonDocument json = JsonDocument.Parse(post.Body!);
        Assert.Equal(100, json.RootElement.GetProperty("movieProposalId").GetInt64());
        Assert.Equal(
            "student@example.com",
            json.RootElement.GetProperty("studentEmail").GetString());

        // The other two screening slots keep their forms.
        Assert.Equal(2, cut.FindAll("form").Count);
        Assert.Empty(cut.FindAll("#vote-1"));
        Assert.Single(cut.FindAll("#vote-2"));
        Assert.Single(cut.FindAll("#vote-3"));
    }

    [Fact]
    public void VotingInASecondSessionIsIndependentOfTheFirst()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, SuccessJson));

        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#studentEmail").Input("student@example.com");

        cut.Find("#proposal-100").Change(true);
        cut.Find("#session-1 form").Submit();
        cut.WaitForState(() => cut.FindAll("#session-1 .alert-success").Count == 1);

        cut.Find("#proposal-200").Change(true);
        cut.Find("#session-2 form").Submit();
        cut.WaitForState(() => cut.FindAll("#session-2 .alert-success").Count == 1);

        List<string> paths = handler.Requests
            .Where(request => request.Method == HttpMethod.Post)
            .Select(request => request.Path)
            .ToList();

        Assert.Equal(
            new[] { "/api/voting-sessions/1/votes", "/api/voting-sessions/2/votes" },
            paths);

        Assert.Single(cut.FindAll("#session-1 .alert-success"));
        Assert.Single(cut.FindAll("#session-2 .alert-success"));
        Assert.Single(cut.FindAll("#vote-3"));
    }

    [Fact]
    public void ConfirmationIsShownOnlyForTheSessionThatWasVotedIn()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, SuccessJson));

        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#studentEmail").Input("student@example.com");
        cut.Find("#proposal-100").Change(true);
        cut.Find("#session-1 form").Submit();

        cut.WaitForState(() => cut.FindAll(".alert-success").Count == 1);

        Assert.Single(cut.FindAll("#session-1 .alert-success"));
        Assert.Empty(cut.FindAll("#session-2 .alert-success"));
        Assert.Empty(cut.FindAll("#session-3 .alert-success"));

        string session = cut.Find("#session-1").TextContent;
        Assert.Contains("Sat 15 Jun", session);
        Assert.Contains("19:30", session);

        string confirmation = cut.Find("#session-1 .alert-success").TextContent;
        Assert.Contains("Dune: Part Two", confirmation);
        Assert.Contains("This vote is final.", confirmation);
    }

    [Fact]
    public void ASessionThatWasVotedInCannotBeSubmittedAgain()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, SuccessJson));

        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#studentEmail").Input("student@example.com");
        cut.Find("#proposal-100").Change(true);
        cut.Find("#session-1 form").Submit();

        cut.WaitForState(() => cut.FindAll("#session-1 .alert-success").Count == 1);

        // The form, its radio group and its submit button are gone.
        Assert.Empty(cut.FindAll("#session-1 form"));
        Assert.Empty(cut.FindAll("#proposal-100"));
        Assert.Contains("Vote recorded", cut.Find("#session-1").TextContent);
    }

    [Fact]
    public void ARejectedDuplicateVoteDoesNotShowSuccessAndStopsFurtherSubmissions()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Conflict,
            """{"error":"You have already voted in this voting session."}"""));

        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#studentEmail").Input("student@example.com");
        cut.Find("#proposal-100").Change(true);
        cut.Find("#session-1 form").Submit();

        cut.WaitForState(() => cut.FindAll("#session-1 .alert-danger").Count == 1);

        Assert.Empty(cut.FindAll(".alert-success"));
        Assert.Contains(
            "You have already voted in this voting session.",
            cut.Find("#session-1 .alert-danger").TextContent);

        // The session is treated as already voted in, the others stay usable.
        Assert.Empty(cut.FindAll("#session-1 form"));
        Assert.Single(cut.FindAll("#vote-2"));
        Assert.Single(cut.FindAll("#vote-3"));
    }

    [Fact]
    public void AMissingEmailDoesNotCallTheApi()
    {
        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#proposal-100").Change(true);
        cut.Find("#session-1 form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Student email is required.", cut.Markup);
    }

    [Fact]
    public void AnInvalidEmailDoesNotCallTheApi()
    {
        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#studentEmail").Input("not-an-email");
        cut.Find("#proposal-100").Change(true);
        cut.Find("#session-1 form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Enter a valid student email address.", cut.Markup);
    }

    [Fact]
    public void VotingWithoutAProposalDoesNotCallTheApi()
    {
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.OK, SuccessJson));

        IRenderedComponent<VoteForMovie> cut = RenderPage();

        cut.Find("#studentEmail").Input("student@example.com");
        cut.Find("#session-1 form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains(
            "Select the movie you want to vote for.",
            cut.Find("#session-1").TextContent);
    }

    [Fact]
    public void ClosedSessionsAreNotOffered()
    {
        handler.VotingSessionsJson =
            """
            [
              {"id":1,"screeningId":6,"startTime":"2030-06-15T19:30","room":"Auditorium 2","status":"CLOSED",
               "proposals":[{"id":100,"movieId":1,"movieTitle":"Dune: Part Two","description":"x","voteCount":1}]},
              {"id":2,"screeningId":7,"startTime":"2030-06-15T22:00","room":"Auditorium 2","status":"OPEN",
               "proposals":[{"id":200,"movieId":1,"movieTitle":"Dune: Part Two","description":"y","voteCount":0}]}
            ]
            """;

        IRenderedComponent<VoteForMovie> cut = RenderPage(forms: 1);

        Assert.Empty(cut.FindAll("#session-1"));
        Assert.Single(cut.FindAll("#session-2 form"));
    }

    private IRenderedComponent<VoteForMovie> RenderPage(int forms = 3)
    {
        IRenderedComponent<VoteForMovie> cut = Render<VoteForMovie>();

        cut.WaitForState(() => cut.FindAll("form").Count == forms);
        return cut;
    }
}
