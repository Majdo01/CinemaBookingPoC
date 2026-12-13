using System.Net;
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

    private const string ClosedSessionsJson =
        """
        [
          {
            "id":2,"screeningId":0,"startTime":"2030-06-15T19:30","room":"Auditorium 2","status":"CLOSED",
            "winnerProposalId":200,"winnerMovieId":1,"winnerMovieTitle":"Dune: Part Two",
            "proposals":[
              {"id":200,"movieId":1,"movieTitle":"Dune: Part Two","description":"First.","voteCount":2}
            ]
          },
          {
            "id":3,"screeningId":0,"startTime":"2030-06-15T22:00","room":"Auditorium 2","status":"CLOSED",
            "winnerProposalId":300,"winnerMovieId":2,"winnerMovieTitle":"Oppenheimer",
            "proposals":[
              {"id":300,"movieId":2,"movieTitle":"Oppenheimer","description":"Second.","voteCount":1}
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
    public void ClosedSessionWithAWinnerOffersToCreateItsScreening()
    {
        handler.VotingSessionsJson = ClosedSessionsJson;

        IRenderedComponent<VotingResults> cut = Render<VotingResults>();

        cut.WaitForState(() => cut.FindAll("section.card").Count == 2);

        var buttons = cut.FindAll("section.card button");
        Assert.Equal(2, buttons.Count);
        // The page orders sessions by start time, newest first.
        Assert.Contains("Create screening for Oppenheimer", buttons[0].TextContent);
        Assert.Contains("Create screening for Dune: Part Two", buttons[1].TextContent);
    }

    [Fact]
    public void CreatingAScreeningShowsSuccessOnlyOnThatSession()
    {
        handler.VotingSessionsJson = ClosedSessionsJson;
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.Created,
                """{"id":77,"movieId":1,"movieTitle":"Dune: Part Two","startTime":"2030-06-15T19:30","room":"Auditorium 2"}"""));

        IRenderedComponent<VotingResults> cut = Render<VotingResults>();
        cut.WaitForState(() => cut.FindAll("section.card button").Count == 2);

        cut.FindAll("section.card button")[0].Click();

        cut.WaitForState(() => cut.FindAll(".alert-success").Count == 1);

        var post = Assert.Single(handler.Requests,
            request => request.Method == HttpMethod.Post);
        Assert.Equal("/api/voting-sessions/3/screening", post.Path);

        var firstCard = cut.FindAll("section.card")[0];
        var secondCard = cut.FindAll("section.card")[1];

        Assert.Contains("Screening created for Oppenheimer.",
            firstCard.TextContent);
        Assert.DoesNotContain("Screening created", secondCard.TextContent);

        // The created session no longer offers the button.
        Assert.Single(cut.FindAll("section.card button"));
    }

    [Fact]
    public void AFailedScreeningCreationShowsAnErrorOnThatSession()
    {
        handler.VotingSessionsJson = ClosedSessionsJson;
        handler.PostHandler = (_, _) => Task.FromResult(
            StubHttpHandler.Json(HttpStatusCode.Conflict,
                """{"error":"A screening has already been created for this voting session."}"""));

        IRenderedComponent<VotingResults> cut = Render<VotingResults>();
        cut.WaitForState(() => cut.FindAll("section.card button").Count == 2);

        cut.FindAll("section.card button")[0].Click();

        cut.WaitForState(() => cut.FindAll(".alert-danger").Count == 1);

        var firstCard = cut.FindAll("section.card")[0];
        Assert.Contains("already been created", firstCard.TextContent);
        Assert.Empty(cut.FindAll(".alert-success"));

        // The button stays available so the administrator can retry.
        Assert.Equal(2, cut.FindAll("section.card button").Count);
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
