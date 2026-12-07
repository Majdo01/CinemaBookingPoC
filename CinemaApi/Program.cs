using Cinema.Grpc;
using CinemaApi.Services;
using Grpc.Net.Client;

AppContext.SetSwitch(
    "System.Net.Http.SocketsHttpHandler.Http2UnencryptedSupport",
    true);

var builder = WebApplication.CreateBuilder(args);

string grpcServerUrl = builder.Configuration["Grpc:ServerUrl"] is { Length: > 0 } configuredUrl
    ? configuredUrl
    : "http://localhost:9090";

builder.Services.AddControllers();

// One channel and one generated client for the whole application lifetime.
builder.Services.AddSingleton(_ => GrpcChannel.ForAddress(grpcServerUrl));
builder.Services.AddSingleton(sp =>
    new ScreeningService.ScreeningServiceClient(
        sp.GetRequiredService<GrpcChannel>()));
builder.Services.AddSingleton(sp =>
    new MovieProposalService.MovieProposalServiceClient(
        sp.GetRequiredService<GrpcChannel>()));
builder.Services.AddSingleton(sp =>
    new MovieVoteService.MovieVoteServiceClient(
        sp.GetRequiredService<GrpcChannel>()));
builder.Services.AddSingleton(sp =>
    new MovieCatalogueService.MovieCatalogueServiceClient(
        sp.GetRequiredService<GrpcChannel>()));
builder.Services.AddSingleton(sp =>
    new VotingResultsService.VotingResultsServiceClient(
        sp.GetRequiredService<GrpcChannel>()));
builder.Services.AddScoped<IScreeningService, ScreeningGrpcService>();
builder.Services.AddScoped<IReservationService, ReservationGrpcService>();
builder.Services.AddScoped<IMovieProposalService, MovieProposalGrpcService>();
builder.Services.AddScoped<IMovieVoteService, MovieVoteGrpcService>();
builder.Services.AddScoped<IVotingResultsService, VotingResultsGrpcService>();
builder.Services.AddScoped<IMovieService, MovieCatalogueGrpcService>();

var app = builder.Build();

app.Logger.LogInformation(
    "Forwarding screening calls to the gRPC server at {GrpcServerUrl}",
    grpcServerUrl);

app.MapGet("/", () => "Cinema API is running.");

app.MapControllers();

app.Run();
