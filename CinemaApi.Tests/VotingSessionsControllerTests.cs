using System.Text.Json;
using Cinema.Grpc;
using CinemaApi.Controllers;
using CinemaApi.DTOs;
using Grpc.Core;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging.Abstractions;

namespace CinemaApi.Tests;

public class VotingSessionsControllerTests
{
    private static readonly JsonSerializerOptions CamelCaseJson =
        new() { PropertyNamingPolicy = JsonNamingPolicy.CamelCase };

    private static VotingSessionsController CreateController(
        FakeMovieProposalService service) =>
        CreateController(service, new FakeMovieVoteService(), new FakeVotingResultsService());

    private static VotingSessionsController CreateController(
        FakeMovieProposalService service,
        FakeMovieVoteService movieVoteService,
        FakeVotingResultsService votingResultsService) =>
        new(
            service,
            movieVoteService,
            votingResultsService,
            NullLogger<VotingSessionsController>.Instance);

    private static CreateVotingSessionRequestDto ValidRequest() =>
        new("2030-06-15T19:30:00", "Auditorium 2", new List<CreateMovieProposalDto?>
        {
            new(1, "Paul and the Fremen."),
            new(2, "The making of the bomb."),
            new(3, "A Tokyo toilet cleaner.")
        });

    private static CreateMovieProposalResponse SuccessfulResponse()
    {
        return new CreateMovieProposalResponse
        {
            Success = true,
            Message = "Movie proposals published successfully.",
            VotingSessionId = 3,
            Status = "OPEN",
            VotingSession = new PublishedVotingSession
            {
                VotingSessionId = 3,
                ScreeningId = 5,
                StartTime = "2030-06-15T19:30:00",
                Room = "Auditorium 2",
                Status = "OPEN",
                Proposals =
                {
                    // Deliberately out of order: the API orders by position.
                    new PublishedMovieProposal
                    {
                        ProposalId = 102,
                        Position = 3,
                        MovieId = 3,
                        MovieTitle = "Perfect Days",
                        Description = "A Tokyo toilet cleaner."
                    },
                    new PublishedMovieProposal
                    {
                        ProposalId = 100,
                        Position = 1,
                        MovieId = 1,
                        MovieTitle = "Dune: Part Two",
                        Description = "Paul and the Fremen."
                    },
                    new PublishedMovieProposal
                    {
                        ProposalId = 101,
                        Position = 2,
                        MovieId = 2,
                        MovieTitle = "Oppenheimer",
                        Description = "The making of the bomb."
                    }
                }
            }
        };
    }

    private static FakeMovieProposalService SuccessfulService() =>
        new() { Handler = (_, _) => Task.FromResult(SuccessfulResponse()) };

    private static RpcException RpcError(StatusCode statusCode, string detail) =>
        new(new Status(statusCode, detail));

    private static JsonElement Serialize(object? value) =>
        JsonDocument.Parse(JsonSerializer.Serialize(value, CamelCaseJson)).RootElement;

    [Fact]
    public async Task CreateVotingSession_ValidRequest_ReturnsTheStoredSession()
    {
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            ValidRequest(),
            CancellationToken.None);

        var ok = Assert.IsType<OkObjectResult>(result);
        JsonElement body = Serialize(ok.Value);

        // The JSON must match CinemaClient.Models.VotingSessionDto key for key.
        Assert.Equal(3, body.GetProperty("id").GetInt64());
        Assert.Equal(5, body.GetProperty("screeningId").GetInt64());
        Assert.Equal("2030-06-15T19:30:00", body.GetProperty("startTime").GetString());
        Assert.Equal("Auditorium 2", body.GetProperty("room").GetString());
        Assert.Equal("OPEN", body.GetProperty("status").GetString());

        JsonElement proposals = body.GetProperty("proposals");
        Assert.Equal(3, proposals.GetArrayLength());

        Assert.Equal(100, proposals[0].GetProperty("id").GetInt64());
        Assert.Equal(1, proposals[0].GetProperty("movieId").GetInt64());
        Assert.Equal("Dune: Part Two", proposals[0].GetProperty("movieTitle").GetString());
        Assert.Equal("Paul and the Fremen.", proposals[0].GetProperty("description").GetString());

        Assert.Equal(101, proposals[1].GetProperty("id").GetInt64());
        Assert.Equal(2, proposals[1].GetProperty("movieId").GetInt64());
        Assert.Equal("Oppenheimer", proposals[1].GetProperty("movieTitle").GetString());

        Assert.Equal(102, proposals[2].GetProperty("id").GetInt64());
        Assert.Equal(3, proposals[2].GetProperty("movieId").GetInt64());
        Assert.Equal("Perfect Days", proposals[2].GetProperty("movieTitle").GetString());

        Assert.Equal(1, service.Calls);
        Assert.Equal("2030-06-15T19:30:00", service.LastRequest!.StartTime);
        Assert.Equal("Auditorium 2", service.LastRequest!.Room);
        Assert.Equal(3, service.LastRequest.Proposals.Count);
        Assert.Equal(1, service.LastRequest.Proposals[0].MovieId);
        Assert.Equal(2, service.LastRequest.Proposals[1].MovieId);
        Assert.Equal(3, service.LastRequest.Proposals[2].MovieId);
    }

    [Fact]
    public async Task CreateVotingSession_NullBody_Returns400()
    {
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            null,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "request body",
            Serialize(badRequest.Value).GetProperty("error").GetString());

        Assert.Equal(0, service.Calls);
    }

    [Fact]
    public async Task CreateVotingSession_MissingProposals_Returns400()
    {
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            new CreateVotingSessionRequestDto("2030-06-15T19:30:00", "Auditorium 2", null),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "movie proposal",
            Serialize(badRequest.Value).GetProperty("error").GetString());

        Assert.Equal(0, service.Calls);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(4)]
    public async Task CreateVotingSession_NotBetweenOneAndThreeProposals_Returns400(int count)
    {
        var request = new CreateVotingSessionRequestDto(
            "2030-06-15T19:30:00",
            "Auditorium 2",
            Enumerable.Range(1, count)
                .Select(index => (CreateMovieProposalDto?)new CreateMovieProposalDto(
                    index, $"Description {index}"))
                .ToList());
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            request,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.Calls);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-1)]
    public async Task CreateVotingSession_MissingMovieId_Returns400(long movieId)
    {
        var request = ValidRequest() with
        {
            Proposals = new List<CreateMovieProposalDto?>
            {
                new(movieId, "Paul and the Fremen."),
                new(2, "The making of the bomb."),
                new(3, "A Tokyo toilet cleaner.")
            }
        };
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            request,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "catalogue",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.Calls);
    }

    [Fact]
    public async Task CreateVotingSession_DuplicateMovies_Returns400()
    {
        var request = ValidRequest() with
        {
            Proposals = new List<CreateMovieProposalDto?>
            {
                new(1, "Paul and the Fremen."),
                new(1, "The making of the bomb."),
                new(3, "A Tokyo toilet cleaner.")
            }
        };
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            request,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "same movie",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.Calls);
    }

    [Theory]
    [InlineData("")]
    [InlineData("   ")]
    [InlineData(null)]
    public async Task CreateVotingSession_EmptyDescription_Returns400(string? description)
    {
        var request = ValidRequest() with
        {
            Proposals = new List<CreateMovieProposalDto?>
            {
                new(1, description),
                new(2, "The making of the bomb."),
                new(3, "A Tokyo toilet cleaner.")
            }
        };
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            request,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "description",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.Calls);
    }

    [Fact]
    public async Task CreateVotingSession_DescriptionLongerThan255Characters_Returns400()
    {
        var request = ValidRequest() with
        {
            Proposals = new List<CreateMovieProposalDto?>
            {
                new(1, new string('A', 256)),
                new(2, "The making of the bomb."),
                new(3, "A Tokyo toilet cleaner.")
            }
        };
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            request,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Contains(
            "255",
            Serialize(badRequest.Value).GetProperty("error").GetString());
        Assert.Equal(0, service.Calls);
    }

    [Fact]
    public async Task CreateVotingSession_NullProposalElement_Returns400()
    {
        var request = ValidRequest() with
        {
            Proposals = new List<CreateMovieProposalDto?>
            {
                new(1, "Paul and the Fremen."),
                null,
                new(3, "A Tokyo toilet cleaner.")
            }
        };
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            request,
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.Calls);
    }

    [Fact]
    public async Task CreateVotingSession_TrimsDescriptionsBeforeForwarding()
    {
        var request = ValidRequest() with
        {
            Proposals = new List<CreateMovieProposalDto?>
            {
                new(1, "  Paul and the Fremen.  "),
                new(2, " The making of the bomb. "),
                new(3, "A Tokyo toilet cleaner.  ")
            }
        };
        var service = SuccessfulService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            request,
            CancellationToken.None);

        Assert.IsType<OkObjectResult>(result);
        Assert.Equal(1, service.LastRequest!.Proposals[0].MovieId);
        Assert.Equal("Paul and the Fremen.", service.LastRequest.Proposals[0].Description);
        Assert.Equal("The making of the bomb.", service.LastRequest.Proposals[1].Description);
        Assert.Equal("A Tokyo toilet cleaner.", service.LastRequest.Proposals[2].Description);
    }

    [Fact]
    public async Task CreateVotingSession_UnknownScreening_Returns404()
    {
        var service = new FakeMovieProposalService
        {
            Handler = (_, _) => throw RpcError(
                StatusCode.NotFound,
                "Screening with id 99 does not exist.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            new CreateVotingSessionRequestDto("2030-06-15T19:30:00", "Auditorium 2", ValidRequest().Proposals),
            CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Screening with id 99 does not exist.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateVotingSession_ExistingSession_Returns409()
    {
        var service = new FakeMovieProposalService
        {
            Handler = (_, _) => throw RpcError(
                StatusCode.AlreadyExists,
                "A voting session already exists for this planned screening slot.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "A voting session already exists for this planned screening slot.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateVotingSession_InvalidArgumentFromServer_Returns400()
    {
        var service = new FakeMovieProposalService
        {
            Handler = (_, _) => throw RpcError(
                StatusCode.InvalidArgument,
                "Movie with id 99 does not exist in the catalogue.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Movie with id 99 does not exist in the catalogue.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateVotingSession_UnavailableServer_Returns503()
    {
        var service = new FakeMovieProposalService
        {
            Handler = (_, _) => throw RpcError(
                StatusCode.Unavailable,
                "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Contains(
            "unavailable",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateVotingSession_UnexpectedServerFailure_Returns502WithoutDetails()
    {
        var service = new FakeMovieProposalService
        {
            Handler = (_, _) => throw RpcError(
                StatusCode.Internal,
                "org.postgresql.util.PSQLException: FATAL: password authentication failed")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);

        string error = Serialize(badGateway.Value).GetProperty("error").GetString()!;
        Assert.DoesNotContain("PSQLException", error);
    }

    [Fact]
    public async Task CreateVotingSession_UnsuccessfulResponse_Returns400()
    {
        var service = new FakeMovieProposalService
        {
            Handler = (_, _) => Task.FromResult(new CreateMovieProposalResponse
            {
                Success = false,
                Message = "Movie proposals could not be published."
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "Movie proposals could not be published.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateVotingSession_ResponseWithoutTheSession_Returns502()
    {
        var service = new FakeMovieProposalService
        {
            Handler = (_, _) => Task.FromResult(new CreateMovieProposalResponse
            {
                Success = true,
                Message = "Movie proposals published successfully.",
                VotingSessionId = 3,
                Status = "OPEN"
            })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateVotingSession(
            ValidRequest(),
            CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);
        Assert.Contains(
            "did not return the published voting session",
            Serialize(badGateway.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreeningFromWinner_ValidRequest_Returns201WithTheScreening()
    {
        var service = new FakeMovieProposalService
        {
            CreateScreeningHandler = (request, _) => Task.FromResult(
                new CreateScreeningFromWinnerResponse
                {
                    Success = true,
                    Message = "Screening created from the winning proposal.",
                    Screening = new Screening
                    {
                        Id = 42,
                        MovieId = 1,
                        MovieTitle = "Dune: Part Two",
                        StartTime = "2030-06-15T19:30:00",
                        Room = "Auditorium 2"
                    }
                })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreeningFromWinner(
            7, CancellationToken.None);

        var created = Assert.IsType<ObjectResult>(result);
        Assert.Equal(201, created.StatusCode);

        JsonElement body = Serialize(created.Value);
        Assert.Equal(42, body.GetProperty("id").GetInt64());
        Assert.Equal(1, body.GetProperty("movieId").GetInt64());
        Assert.Equal("Dune: Part Two", body.GetProperty("movieTitle").GetString());
        Assert.Equal("2030-06-15T19:30:00", body.GetProperty("startTime").GetString());
        Assert.Equal("Auditorium 2", body.GetProperty("room").GetString());

        Assert.Equal(1, service.CreateScreeningCalls);
        Assert.Equal(7, service.LastCreateScreeningRequest!.VotingSessionId);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(-1)]
    public async Task CreateScreeningFromWinner_InvalidSessionId_Returns400(
        long votingSessionId)
    {
        var service = new FakeMovieProposalService();
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreeningFromWinner(
            votingSessionId, CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(0, service.CreateScreeningCalls);
    }

    [Fact]
    public async Task CreateScreeningFromWinner_UnknownSession_Returns404()
    {
        var service = new FakeMovieProposalService
        {
            CreateScreeningHandler = (_, _) => throw RpcError(
                StatusCode.NotFound, "Voting session does not exist.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreeningFromWinner(
            99, CancellationToken.None);

        ObjectResult notFound = Assert.IsType<ObjectResult>(result);
        Assert.Equal(404, notFound.StatusCode);
        Assert.Equal(
            "Voting session does not exist.",
            Serialize(notFound.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreeningFromWinner_AlreadyCreated_Returns409()
    {
        var service = new FakeMovieProposalService
        {
            CreateScreeningHandler = (_, _) => throw RpcError(
                StatusCode.FailedPrecondition,
                "A screening has already been created for this voting session.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreeningFromWinner(
            7, CancellationToken.None);

        ObjectResult conflict = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflict.StatusCode);
        Assert.Equal(
            "A screening has already been created for this voting session.",
            Serialize(conflict.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreeningFromWinner_UnavailableServer_Returns503()
    {
        var service = new FakeMovieProposalService
        {
            CreateScreeningHandler = (_, _) => throw RpcError(
                StatusCode.Unavailable, "Error connecting to subchannel.")
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreeningFromWinner(
            7, CancellationToken.None);

        ObjectResult unavailable = Assert.IsType<ObjectResult>(result);
        Assert.Equal(503, unavailable.StatusCode);
        Assert.Contains(
            "unavailable",
            Serialize(unavailable.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreeningFromWinner_UnsuccessfulResponse_Returns400()
    {
        var service = new FakeMovieProposalService
        {
            CreateScreeningHandler = (_, _) => Task.FromResult(
                new CreateScreeningFromWinnerResponse
                {
                    Success = false,
                    Message = "The voting session has no winning proposal."
                })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreeningFromWinner(
            7, CancellationToken.None);

        ObjectResult badRequest = Assert.IsType<ObjectResult>(result);
        Assert.Equal(400, badRequest.StatusCode);
        Assert.Equal(
            "The voting session has no winning proposal.",
            Serialize(badRequest.Value).GetProperty("error").GetString());
    }

    [Fact]
    public async Task CreateScreeningFromWinner_ResponseWithoutScreening_Returns502()
    {
        var service = new FakeMovieProposalService
        {
            CreateScreeningHandler = (_, _) => Task.FromResult(
                new CreateScreeningFromWinnerResponse
                {
                    Success = true,
                    Message = "Screening created from the winning proposal."
                })
        };
        var controller = CreateController(service);

        IActionResult result = await controller.CreateScreeningFromWinner(
            7, CancellationToken.None);

        ObjectResult badGateway = Assert.IsType<ObjectResult>(result);
        Assert.Equal(502, badGateway.StatusCode);
    }
}
