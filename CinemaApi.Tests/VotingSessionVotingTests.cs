using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using CinemaApi.DTOs;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

public class VotingSessionVotingTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static VotingSessionsController CreateController(
        FakeMovieVoteService? movieVoteService = null,
        FakeVotingResultsService? votingResultsService = null) =>
        new(
            new FakeMovieProposalService(),
            movieVoteService ?? new FakeMovieVoteService(),
            votingResultsService ?? new FakeVotingResultsService(),
            NullLogger<VotingSessionsController>.Instance);

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    private static RpcException RpcError(StatusCode statusCode, string detail) =>
        new(new Status(statusCode, detail));

    private static GetAllVotingResultsResponse StoredSessions() =>
        new()
        {
            Sessions =
            {
                new VotingSessionResult
                {
                    VotingSessionId = 3,
                    ScreeningId = 5,
                    StartTime = "2030-06-15T19:30",
                    Room = "Auditorium 2",
                    Status = "OPEN",
                    Proposals =
                    {
                        new VotingResult
                        {
                            ProposalId = 100,
                            VotingSessionId = 3,
                            MovieId = 1,
                            MovieTitle = "Dune: Part Two",
                            Description = "Paul and the Fremen.",
                            VoteCount = 2
                        },
                        new VotingResult
                        {
                            ProposalId = 101,
                            VotingSessionId = 3,
                            MovieId = 2,
                            MovieTitle = "Oppenheimer",
                            Description = "The making of the bomb.",
                            VoteCount = 1
                        }
                    }
                }
            }
        };

    [Fact]
    public async Task GetVotingSessions_ReturnsTheShapeTheBlazorPagesRead()
    {
        var results = new FakeVotingResultsService
        {
            Handler = _ => Task.FromResult(StoredSessions())
        };
        var controller = CreateController(votingResultsService: results);

        IActionResult result = await controller.GetVotingSessions(CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        var body = Assert.IsAssignableFrom<IEnumerable<object>>(ok.Value).ToList();
        Assert.Single(body);

        JsonElement session = Serialize(body[0]);

        // These property names must match CinemaClient.Models.VotingSessionDto.
        Assert.Equal(3, session.GetProperty("id").GetInt64());
        Assert.Equal(5, session.GetProperty("screeningId").GetInt64());
        Assert.Equal("2030-06-15T19:30", session.GetProperty("startTime").GetString());
        Assert.Equal("Auditorium 2", session.GetProperty("room").GetString());
        Assert.Equal("OPEN", session.GetProperty("status").GetString());

        JsonElement proposals = session.GetProperty("proposals");
        Assert.Equal(2, proposals.GetArrayLength());

        // ProposalId is exposed as "id" for the client DTO.
        Assert.Equal(100, proposals[0].GetProperty("id").GetInt64());
        Assert.Equal(1, proposals[0].GetProperty("movieId").GetInt64());
        Assert.Equal("Dune: Part Two", proposals[0].GetProperty("movieTitle").GetString());
        Assert.Equal("Paul and the Fremen.", proposals[0].GetProperty("description").GetString());
        Assert.Equal(2, proposals[0].GetProperty("voteCount").GetInt64());
        Assert.False(proposals[0].TryGetProperty("proposalId", out _));

        Assert.Equal(101, proposals[1].GetProperty("id").GetInt64());
        Assert.Equal(1, proposals[1].GetProperty("voteCount").GetInt64());

        Assert.Equal(1, results.Calls);
    }

    [Fact]
    public async Task GetVotingSessions_WithoutSessions_ReturnsAnEmptyList()
    {
        var results = new FakeVotingResultsService
        {
            Handler = _ => Task.FromResult(new GetAllVotingResultsResponse())
        };
        var controller = CreateController(votingResultsService: results);

        IActionResult result = await controller.GetVotingSessions(CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        Assert.Empty(Assert.IsAssignableFrom<IEnumerable<object>>(ok.Value));
    }

    [Fact]
    public async Task GetVotingSessions_UnavailableServer_Returns503()
    {
        var results = new FakeVotingResultsService
        {
            Handler = _ => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(votingResultsService: results);

        IActionResult result = await controller.GetVotingSessions(CancellationToken.None);

        var unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Contains(
            "unavailable",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task SubmitVote_ValidRequest_RecordsTheVoteInTheSessionFromTheUrl()
    {
        var votes = new FakeMovieVoteService
        {
            SubmitHandler = (_, _) => Task.FromResult(new SubmitVoteResponse
            {
                Success = true,
                Message = "Vote submitted successfully.",
                Results =
                {
                    new VotingResult
                    {
                        ProposalId = 100,
                        VotingSessionId = 3,
                        MovieId = 1,
                        MovieTitle = "Dune: Part Two",
                        Description = "Paul and the Fremen.",
                        VoteCount = 1
                    }
                }
            })
        };
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            3,
            new SubmitVoteRequestDto(100, "student@example.com"),
            CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        JsonElement body = Serialize(ok.Value);
        Assert.Equal("Vote submitted successfully.", body.GetProperty("message").GetString());
        Assert.Equal(1, body.GetProperty("results")[0].GetProperty("voteCount").GetInt64());

        // The URL session is checked against the stored proposals first.
        Assert.Equal(1, votes.ResultsCalls);
        Assert.Equal(3, votes.LastResultsRequest!.VotingSessionId);

        Assert.Equal(1, votes.SubmitCalls);
        Assert.Equal(100, votes.LastSubmitRequest!.MovieProposalId);
        Assert.Equal("student@example.com", votes.LastSubmitRequest.StudentEmail);
    }

    [Fact]
    public async Task SubmitVote_ProposalFromAnotherSession_Returns400AndDoesNotVote()
    {
        var votes = new FakeMovieVoteService
        {
            ResultsHandler = (_, _) => Task.FromResult(new GetVotingResultsResponse
            {
                Results =
                {
                    new VotingResult
                    {
                        ProposalId = 200,
                        VotingSessionId = 4,
                        MovieId = 2,
                        MovieTitle = "Oppenheimer",
                        Description = "Another screening slot.",
                        VoteCount = 0
                    }
                }
            })
        };
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            3,
            new SubmitVoteRequestDto(100, "student@example.com"),
            CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "does not belong to this voting session",
            Serialize(badRequest.Value).GetProperty("error").GetString());

        Assert.Equal(0, votes.SubmitCalls);
    }

    [Fact]
    public async Task SubmitVote_DuplicateVote_Returns409()
    {
        var votes = new FakeMovieVoteService
        {
            SubmitHandler = (_, _) => throw RpcError(
                StatusCode.AlreadyExists,
                "You have already voted in this voting session.")
        };
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            3,
            new SubmitVoteRequestDto(100, "student@example.com"),
            CancellationToken.None);

        var conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "You have already voted in this voting session.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task SubmitVote_UnknownSession_Returns404()
    {
        var votes = new FakeMovieVoteService
        {
            ResultsHandler = (_, _) => throw RpcError(
                StatusCode.NotFound,
                "Voting session does not exist.")
        };
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            99,
            new SubmitVoteRequestDto(100, "student@example.com"),
            CancellationToken.None);

        var notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Voting session does not exist.",
            Serialize(notFound.Value).GetProperty("error").GetString());
        Assert.Equal(0, votes.SubmitCalls);
    }

    [Fact]
    public async Task SubmitVote_UnavailableServer_Returns503()
    {
        var votes = new FakeMovieVoteService
        {
            SubmitHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Database is unavailable.")
        };
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            3,
            new SubmitVoteRequestDto(100, "student@example.com"),
            CancellationToken.None);

        var unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
    }

    [Theory]
    [InlineData("")]
    [InlineData("   ")]
    [InlineData("not-an-email")]
    public async Task SubmitVote_InvalidEmail_Returns400WithoutCallingTheServer(
        string email)
    {
        var votes = new FakeMovieVoteService();
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            3,
            new SubmitVoteRequestDto(100, email),
            CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, votes.ResultsCalls);
        Assert.Equal(0, votes.SubmitCalls);
    }

    [Fact]
    public async Task SubmitVote_MissingBody_Returns400()
    {
        var votes = new FakeMovieVoteService();
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            3,
            null,
            CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "request body",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, votes.SubmitCalls);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-1)]
    public async Task SubmitVote_NonPositiveSessionId_Returns400(long votingSessionId)
    {
        var votes = new FakeMovieVoteService();
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            votingSessionId,
            new SubmitVoteRequestDto(100, "student@example.com"),
            CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, votes.ResultsCalls);
        Assert.Equal(0, votes.SubmitCalls);
    }

    [Fact]
    public async Task SubmitVote_UnsuccessfulResponse_Returns400()
    {
        var votes = new FakeMovieVoteService
        {
            SubmitHandler = (_, _) => Task.FromResult(new SubmitVoteResponse
            {
                Success = false,
                Message = "The voting session is closed."
            })
        };
        var controller = CreateController(votes);

        IActionResult result = await controller.SubmitVote(
            3,
            new SubmitVoteRequestDto(100, "student@example.com"),
            CancellationToken.None);

        var badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "The voting session is closed.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }
}
