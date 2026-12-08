using Cinema.Grpc;
using CinemaApi.Helpers;
using CinemaApi.Options;
using CinemaApi.Services;
using Grpc.Net.Client;
using Microsoft.AspNetCore.Authentication.JwtBearer;

AppContext.SetSwitch(
    "System.Net.Http.SocketsHttpHandler.Http2UnencryptedSupport",
    true);

var builder = WebApplication.CreateBuilder(args);

string grpcServerUrl = builder.Configuration["Grpc:ServerUrl"] is { Length: > 0 } configuredUrl
    ? configuredUrl
    : "http://localhost:9090";

// Administrator tokens: the key comes from configuration or JWT_SIGNING_KEY,
// never from a committed file. Without one a random per-process key is used so
// the application still runs in development.
var jwtOptions = builder.Configuration
                     .GetSection(JwtOptions.SectionName)
                     .Get<JwtOptions>()
                 ?? new JwtOptions();

jwtOptions.SigningKey = JwtSigningKey.Resolve(builder.Configuration);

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
builder.Services.AddSingleton(sp =>
    new AdminAuthenticationService.AdminAuthenticationServiceClient(
        sp.GetRequiredService<GrpcChannel>()));

builder.Services.AddSingleton(jwtOptions);
builder.Services.AddSingleton<IJwtTokenService, JwtTokenService>();

builder.Services.AddScoped<IScreeningService, ScreeningGrpcService>();
builder.Services.AddScoped<IReservationService, ReservationGrpcService>();
builder.Services.AddScoped<IMovieProposalService, MovieProposalGrpcService>();
builder.Services.AddScoped<IMovieVoteService, MovieVoteGrpcService>();
builder.Services.AddScoped<IVotingResultsService, VotingResultsGrpcService>();
builder.Services.AddScoped<IMovieService, MovieCatalogueGrpcService>();
builder.Services.AddScoped<IAdminAuthenticationService, AdminAuthenticationGrpcService>();

// Only administrators authenticate. Every other endpoint stays open so the
// anonymous student flows are unaffected.
builder.Services
    .AddAuthentication(JwtBearerDefaults.AuthenticationScheme)
    .AddJwtBearer(options =>
    {
        options.TokenValidationParameters =
            JwtTokenService.CreateValidationParameters(jwtOptions);

        // "role" in the token becomes ClaimTypes.Role, which is what
        // [Authorize(Roles = "ADMIN")] reads.
        options.MapInboundClaims = true;
    });

builder.Services.AddAuthorization();

var app = builder.Build();

app.Logger.LogInformation(
    "Forwarding screening calls to the gRPC server at {GrpcServerUrl}",
    grpcServerUrl);

if (JwtSigningKey.IsEphemeral(builder.Configuration))
{
    app.Logger.LogWarning(
        "No JWT signing key is configured, so a random one was generated for " +
        "this process. Administrator tokens stop working when the API restarts. " +
        "Set Jwt:SigningKey or the {EnvironmentVariable} environment variable.",
        JwtOptions.SigningKeyEnvironmentVariable);
}

// Authentication must run before authorization: the bearer token is validated
// here and the ADMIN role is checked by the endpoint's [Authorize] attribute.
app.UseAuthentication();
app.UseAuthorization();

app.MapGet("/", () => "Cinema API is running.");

app.MapControllers();

app.Run();

/// <summary>Exposed so integration tests can host the real API pipeline.</summary>
public partial class Program;
