using System.Reflection;
using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

/// <summary>
/// POST api/voting-sessions/{id}/close and
/// DELETE api/movie-proposals/{id}. These two routes are what the
/// administrator's proposal management page calls.
/// </summary>
public class MovieProposalManagementTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static VotingSessionsController CreateSessionsController(
        FakeMovieProposalService service) =>
        new(
            service,
            new FakeMovieVoteService(),
            new FakeVotingResultsService(),
            NullLogger<VotingSessionsController>.Instance);

    private static MovieProposalsController CreateProposalsController(
        FakeMovieProposalService service) =>
        new(service, NullLogger<MovieProposalsController>.Instance);

    private static RpcException RpcError(StatusCode statusCode, string detail) =>
        new(new Status(statusCode, detail));

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    [Fact]
    public void RoutesMatchTheRoutesTheClientCalls()
    {
        MethodInfo close = typeof(VotingSessionsController)
            .GetMethod(nameof(VotingSessionsController.CloseVotingSession))!;
        MethodInfo remove = typeof(MovieProposalsController)
            .GetMethod(nameof(MovieProposalsController.RemoveMovieProposal))!;

        Assert.Equal(
            "{votingSessionId:long}/close",
            close.GetCustomAttribute<HttpPostAttribute>()!.Template);
        Assert.Equal(
            "api/voting-sessions",
            typeof(VotingSessionsController).GetCustomAttribute<RouteAttribute>()!.Template);
        Assert.Equal(
            "{proposalId:long}",
            remove.GetCustomAttribute<HttpDeleteAttribute>()!.Template);
        Assert.Equal(
            "api/movie-proposals",
            typeof(MovieProposalsController).GetCustomAttribute<RouteAttribute>()!.Template);
    }

    [Fact]
    public async Task CloseVotingSession_ValidRequest_ReturnsTheStoredStatus()
    {
        var service = new FakeMovieProposalService
        {
            CloseHandler = (request, _) => Task.FromResult(
                new CloseVotingSessionResponse
                {
                    Success = true,
                    Message = "Voting session closed successfully.",
                    VotingSessionId = request.VotingSessionId,
                    Status = "CLOSED",
                    VotingDeadline = "2030-06-15T19:30:00"
                })
        };
        VotingSessionsController controller = CreateSessionsController(service);

        IActionResult result = await controller.CloseVotingSession(
            7, CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        JsonElement body = Serialize(ok.Value);
        Assert.Equal(7, body.GetProperty("id").GetInt64());
        Assert.Equal("CLOSED", body.GetProperty("status").GetString());
        Assert.Equal(
            "2030-06-15T19:30:00",
            body.GetProperty("votingDeadline").GetString());

        Assert.Equal(1, service.CloseCalls);
        Assert.Equal(7, service.LastCloseRequest!.VotingSessionId);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-1)]
    public async Task CloseVotingSession_InvalidId_Returns400WithoutCallingTheService(
        long votingSessionId)
    {
        var service = new FakeMovieProposalService();
        VotingSessionsController controller = CreateSessionsController(service);

        IActionResult result = await controller.CloseVotingSession(
            votingSessionId, CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.CloseCalls);
    }

    [Fact]
    public async Task CloseVotingSession_UnknownSession_Returns404()
    {
        var service = new FakeMovieProposalService
        {
            CloseHandler = (_, _) => throw RpcError(
                StatusCode.NotFound, "Voting session does not exist.")
        };
        VotingSessionsController controller = CreateSessionsController(service);

        IActionResult result = await controller.CloseVotingSession(
            99, CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Voting session does not exist.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CloseVotingSession_AlreadyClosed_Returns409()
    {
        var service = new FakeMovieProposalService
        {
            CloseHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "Voting session is already closed.")
        };
        VotingSessionsController controller = CreateSessionsController(service);

        IActionResult result = await controller.CloseVotingSession(
            7, CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "Voting session is already closed.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CloseVotingSession_UnavailableServer_Returns503()
    {
        var service = new FakeMovieProposalService
        {
            CloseHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable, "Error connecting to subchannel.")
        };
        VotingSessionsController controller = CreateSessionsController(service);

        IActionResult result = await controller.CloseVotingSession(
            7, CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
    }

    [Fact]
    public async Task RemoveMovieProposal_ValidRequest_ReturnsTheStoredStatus()
    {
        var service = new FakeMovieProposalService
        {
            RemoveHandler = (request, _) => Task.FromResult(
                new RemoveMovieProposalResponse
                {
                    Success = true,
                    Message = "Movie proposal removed successfully.",
                    ProposalId = request.ProposalId,
                    VotingSessionId = 7,
                    Status = "REMOVED"
                })
        };
        MovieProposalsController controller = CreateProposalsController(service);

        IActionResult result = await controller.RemoveMovieProposal(
            42, CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        JsonElement body = Serialize(ok.Value);
        Assert.Equal(42, body.GetProperty("id").GetInt64());
        Assert.Equal(7, body.GetProperty("votingSessionId").GetInt64());
        Assert.Equal("REMOVED", body.GetProperty("status").GetString());

        Assert.Equal(1, service.RemoveCalls);
        Assert.Equal(42, service.LastRemoveRequest!.ProposalId);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-1)]
    public async Task RemoveMovieProposal_InvalidId_Returns400WithoutCallingTheService(
        long proposalId)
    {
        var service = new FakeMovieProposalService();
        MovieProposalsController controller = CreateProposalsController(service);

        IActionResult result = await controller.RemoveMovieProposal(
            proposalId, CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.RemoveCalls);
    }

    [Fact]
    public async Task RemoveMovieProposal_UnknownProposal_Returns404()
    {
        var service = new FakeMovieProposalService
        {
            RemoveHandler = (_, _) => throw RpcError(
                StatusCode.NotFound, "Movie proposal does not exist.")
        };
        MovieProposalsController controller = CreateProposalsController(service);

        IActionResult result = await controller.RemoveMovieProposal(
            99, CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Movie proposal does not exist.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task RemoveMovieProposal_AlreadyRemoved_Returns409()
    {
        var service = new FakeMovieProposalService
        {
            RemoveHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "Movie proposal is already removed.")
        };
        MovieProposalsController controller = CreateProposalsController(service);

        IActionResult result = await controller.RemoveMovieProposal(
            42, CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "Movie proposal is already removed.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }
}
