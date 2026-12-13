using System.Reflection;
using CinemaApi.Controllers;
using CinemaApi.Helpers;
using Microsoft.AspNetCore.Authorization;

namespace CinemaApi.Tests;

/// <summary>
/// Guards the split between administrator and student endpoints at the level of
/// the attributes that enforce it, so a new administrator action cannot be added
/// without the ADMIN role, and a student action cannot quietly require one.
/// </summary>
public class EndpointAuthorizationTests
{
    private static MethodInfo Action<TController>(string name) =>
        typeof(TController).GetMethod(name)
        ?? throw new InvalidOperationException(
            $"{typeof(TController).Name} has no action {name}.");

    private static IReadOnlyList<AuthorizeAttribute> AuthorizeOn(MethodInfo method) =>
        method.GetCustomAttributes<AuthorizeAttribute>(inherit: true)
            .Concat(method.DeclaringType!
                .GetCustomAttributes<AuthorizeAttribute>(inherit: true))
            .ToList();

    private static bool RequiresAdmin(MethodInfo method) =>
        AuthorizeOn(method).Any(attribute =>
            string.Equals(attribute.Roles, AdminRoles.Admin, StringComparison.Ordinal));

    [Fact]
    public void AdministratorActionsRequireTheAdminRole()
    {
        Assert.True(
            RequiresAdmin(Action<ScreeningsController>(nameof(ScreeningsController.CreateScreening))),
            "creating a screening must require the ADMIN role");

        Assert.True(
            RequiresAdmin(Action<ScreeningsController>(nameof(ScreeningsController.UpdateScreening))),
            "updating a screening must require the ADMIN role");

        Assert.True(
            RequiresAdmin(Action<ScreeningsController>(nameof(ScreeningsController.CancelScreening))),
            "cancelling a screening must require the ADMIN role");

        Assert.True(
            RequiresAdmin(Action<VotingSessionsController>(nameof(VotingSessionsController.CreateVotingSession))),
            "publishing movie proposals must require the ADMIN role");

        Assert.True(
            RequiresAdmin(Action<VotingSessionsController>(nameof(VotingSessionsController.CloseVotingSession))),
            "closing a voting session must require the ADMIN role");

        Assert.True(
            RequiresAdmin(Action<VotingSessionsController>(nameof(VotingSessionsController.CreateScreeningFromWinner))),
            "creating a screening from the winner must require the ADMIN role");

        Assert.True(
            RequiresAdmin(Action<MovieProposalsController>(nameof(MovieProposalsController.RemoveMovieProposal))),
            "removing a movie proposal must require the ADMIN role");

        Assert.True(
            RequiresAdmin(Action<AdminReservationsController>(nameof(AdminReservationsController.GetReservations))),
            "the administrative reservation list must require the ADMIN role");
    }

    [Fact]
    public void StudentActionsDoNotRequireAToken()
    {
        MethodInfo[] studentActions =
        {
            Action<ScreeningsController>(nameof(ScreeningsController.GetScreenings)),
            Action<ReservationsController>(nameof(ReservationsController.GetReservations)),
            Action<ReservationsController>(nameof(ReservationsController.CreateReservation)),
            Action<ReservationsController>(nameof(ReservationsController.CancelReservation)),
            Action<ReservationsController>(nameof(ReservationsController.GetReservationsByEmail)),
            Action<MoviesController>(nameof(MoviesController.GetMovies)),
            Action<VotingSessionsController>(nameof(VotingSessionsController.GetVotingSessions)),
            Action<VotingSessionsController>(nameof(VotingSessionsController.SubmitVote)),
            Action<MovieVotesController>(nameof(MovieVotesController.GetOpenMovieProposals)),
            Action<MovieVotesController>(nameof(MovieVotesController.SubmitVote)),
            Action<MovieVotesController>(nameof(MovieVotesController.GetVotingResults))
        };

        foreach (MethodInfo action in studentActions)
        {
            Assert.Empty(AuthorizeOn(action));
        }
    }

    [Fact]
    public void TheLoginEndpointIsPublic()
    {
        MethodInfo login = Action<AuthController>(nameof(AuthController.Login));

        Assert.NotEmpty(login.GetCustomAttributes<AllowAnonymousAttribute>(inherit: true));
        Assert.Empty(AuthorizeOn(login));
    }
}
