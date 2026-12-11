using Bunit;
using CinemaClient.Components.Pages.Admin;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

public class VotingResultsTests : BunitContext
{
    private const string SessionsJson =
        """
        [
          {
            "id":1,"screeningId":6,"startTime":"2030-06-15T19:30","room":"Auditorium 2","status":"OPEN",
            "proposals":[
              {"id":100,"movieId":1,"movieTitle":"Dune: Part Two","description":"First.","voteCount":2},
              {"id":101,"movieId":2,"movieTitle":"Oppenheimer","description":"Second.","voteCount":1},
              {"id":102,"movieId":3,"movieTitle":"Perfect Days","description":"Third.","voteCount":0}
            ]
          },
          {
            "id":2,"screeningId":7,"startTime":"2030-06-15T22:00","room":"Auditorium 2","status":"CLOSED",
            "proposals":[
              {"id":200,"movieId":1,"movieTitle":"Dune: Part Two","description":"Evening.","voteCount":1}
            ]
          }
        ]
        """;

    private readonly StubHttpHandler handler = new();

    public VotingResultsTests()
    {
        handler.VotingSessionsJson = SessionsJson;

        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));

        TestAdmin.RegisterSignedInAdmin(Services);
    }

    [Fact]
    public void DisplaysEverySessionWithItsProposalResults()
    {
        IRenderedComponent<VotingResults> cut = Render<VotingResults>();

        cut.WaitForState(() => cut.FindAll("section.card").Count == 2);

        var get = Assert.Single(handler.Requests);
        Assert.Equal(HttpMethod.Get, get.Method);
        Assert.Equal("/api/voting-sessions", get.Path);

        string markup = cut.Markup;

        Assert.Contains("Sat 15 Jun", markup);
        Assert.Contains("19:30", markup);
        Assert.Contains("22:00", markup);
        Assert.Contains("3 votes in total", markup);
        Assert.Contains("Dune: Part Two", markup);
        Assert.Contains("2 votes", markup);
        Assert.Contains("1 vote", markup);
        Assert.Contains("Voting open", markup);
        Assert.Contains("Voting closed", markup);
    }

    [Fact]
    public void WithoutSessionsItShowsTheEmptyStateAndTheAbsoluteCreateLink()
    {
        handler.VotingSessionsJson = "[]";

        IRenderedComponent<VotingResults> cut = Render<VotingResults>();

        cut.WaitForState(() => cut.FindAll(".alert-info").Count == 1);

        Assert.Single(cut.FindAll("a[href='/admin/movie-proposals/create']"));
        Assert.Contains("No voting sessions have been published yet", cut.Markup);
    }
}
