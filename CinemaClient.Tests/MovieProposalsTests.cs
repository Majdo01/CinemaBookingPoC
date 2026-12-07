using Bunit;
using CinemaClient.Components.Pages.Student;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

public class MovieProposalsTests : BunitContext
{
    private const string SessionsJson =
        """
        [
          {
            "id":1,"screeningId":6,"startTime":"2030-06-15T19:30","room":"Auditorium 2","status":"OPEN",
            "proposals":[
              {"id":100,"movieId":1,"movieTitle":"Dune: Part Two","description":"First.","voteCount":2},
              {"id":101,"movieId":2,"movieTitle":"Oppenheimer","description":"Second.","voteCount":1}
            ]
          }
        ]
        """;

    private readonly StubHttpHandler handler = new();

    public MovieProposalsTests()
    {
        handler.VotingSessionsJson = SessionsJson;

        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));
    }

    [Fact]
    public void LoadsTheProposalsFromTheRestoredRouteAndShowsTheirVoteCounts()
    {
        IRenderedComponent<MovieProposals> cut = Render<MovieProposals>();

        cut.WaitForState(() => cut.FindAll("section").Count == 1);

        var get = Assert.Single(handler.Requests);
        Assert.Equal(HttpMethod.Get, get.Method);
        Assert.Equal("/api/voting-sessions", get.Path);

        string markup = cut.Markup;
        Assert.Contains("Dune: Part Two", markup);
        Assert.Contains("Oppenheimer", markup);
        Assert.Contains("2 votes", markup);
        Assert.Contains("1 vote", markup);
        Assert.Contains("3 votes in total", markup);
        Assert.Single(cut.FindAll("a[href='voting']"));
    }
}
