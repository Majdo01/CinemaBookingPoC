using System.Net;
using Bunit;
using CinemaClient.Components.Pages.Student;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

/// <summary>
/// The cancellation page: find the reservations of one student by email,
/// choose one, confirm, and see the seat released. No Cinema API is involved.
/// </summary>
public class CancelReservationTests : BunitContext
{
    private const string TwoReservationsJson =
        """
        [
          {"id":5,"screeningId":10,"seatNumber":"A5","firstName":"Ada","lastName":"Lovelace","studentEmail":"ada@via.dk","movieTitle":"Dune: Part Two","startTime":"2026-12-05T21:00:00","room":"Sal 2"},
          {"id":6,"screeningId":11,"seatNumber":"B2","firstName":"Ada","lastName":"Lovelace","studentEmail":"ada@via.dk","movieTitle":"Oppenheimer","startTime":"2026-12-06T18:15:00","room":"Sal 3"}
        ]
        """;

    private const string RemainingReservationJson =
        """
        [
          {"id":6,"screeningId":11,"seatNumber":"B2","firstName":"Ada","lastName":"Lovelace","studentEmail":"ada@via.dk","movieTitle":"Oppenheimer","startTime":"2026-12-06T18:15:00","room":"Sal 3"}
        ]
        """;

    private const string NoReservationsJson = "[]";

    private readonly StubHttpHandler handler = new();

    public CancelReservationTests()
    {
        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));
    }

    [Fact]
    public void LookingUpReservationsShowsThemWithTheirScreeningDetails()
    {
        handler.EmailReservationResponses.Enqueue(TwoReservationsJson);

        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "Ada@VIA.dk");

        // The address is trimmed and lower-cased, and sent as the lookup path.
        Assert.Equal("/api/reservations/ada%40via.dk", Assert
            .Single(handler.Requests).Path);

        Assert.Equal(2, cut.FindAll("table tbody tr").Count);

        string markup = cut.Markup;
        Assert.Contains("Dune: Part Two", markup);
        Assert.Contains("05.12.2026", markup);
        Assert.Contains("21:00", markup);
        Assert.Contains("Sal 2", markup);
        Assert.Contains("A5", markup);

        Assert.Contains("Oppenheimer", markup);
        Assert.Contains("06.12.2026", markup);
        Assert.Contains("18:15", markup);
        Assert.Contains("Sal 3", markup);
        Assert.Contains("B2", markup);
    }

    [Fact]
    public void AStudentWithoutReservationsSeesTheEmptyMessage()
    {
        handler.EmailReservationResponses.Enqueue(NoReservationsJson);

        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "grace@via.dk");

        Assert.Contains("No reservations found for this email address.", cut.Markup);
        Assert.Empty(cut.FindAll("table tbody tr"));
    }

    [Fact]
    public void AnInvalidEmailIsRejectedBeforeTheApiIsCalled()
    {
        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "ada@via");

        Assert.Contains("Please enter a valid email address.", cut.Markup);
        Assert.Empty(handler.Requests);
    }

    [Fact]
    public void AnUnavailableServiceIsExplainedOnThePage()
    {
        handler.EmailHandler = _ => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.ServiceUnavailable,
            """{"error":"The Cinema application server is unavailable."}"""));

        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "ada@via.dk");

        Assert.Contains(
            "The reservation service is currently unavailable. Please try again.",
            cut.Find(".alert-danger").TextContent);
        Assert.Empty(cut.FindAll("table tbody tr"));
    }

    [Fact]
    public void SelectingAReservationOnlyAsksForConfirmation()
    {
        handler.EmailReservationResponses.Enqueue(TwoReservationsJson);

        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "ada@via.dk");

        SelectFirstReservation(cut);

        Assert.Contains("Dune: Part Two", cut.Markup);
        Assert.Contains("Sal 2", cut.Markup);

        // Nothing has been cancelled yet.
        Assert.Equal(0, handler.DeleteCount);
    }

    [Fact]
    public void ConfirmingCancellationDeletesTheReservationAndShowsSuccess()
    {
        handler.DeleteHandler = _ => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.OK,
            """{"success":true,"message":"Reservation cancelled successfully."}"""));
        handler.EmailReservationResponses.Enqueue(TwoReservationsJson);
        handler.EmailReservationResponses.Enqueue(RemainingReservationJson);

        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "ada@via.dk");
        SelectFirstReservation(cut);
        cut.Find("button.btn-danger").Click();

        var delete = Assert.Single(
            handler.Requests, request => request.Method == HttpMethod.Delete);
        Assert.Equal("/api/reservations/5?email=ada%40via.dk", delete.Path);

        string confirmation = cut.Find(".alert-success").TextContent;
        Assert.Contains("Reservation cancelled", confirmation);
        Assert.Contains(
            """Reservation #5 for "Dune: Part Two", 05.12.2026 at 21:00 in Sal 2 (seat A5) was cancelled.""",
            confirmation);
        Assert.Contains("Seat A5 is available again", confirmation);

        // The list was reloaded, so only the student's other reservation remains.
        Assert.Single(cut.FindAll("ul.list-unstyled li"));
        Assert.Contains(
            "Oppenheimer", cut.Find("ul.list-unstyled li").TextContent);
    }

    [Fact]
    public void CancellingAReservationThatIsAlreadyGoneReportsItAndRefreshesTheList()
    {
        handler.DeleteHandler = _ => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.NotFound,
            """{"error":"The reservation does not exist or is no longer active."}"""));
        handler.EmailReservationResponses.Enqueue(TwoReservationsJson);
        handler.EmailReservationResponses.Enqueue(RemainingReservationJson);

        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "ada@via.dk");
        SelectFirstReservation(cut);
        cut.Find("button.btn-danger").Click();

        Assert.Contains(
            "The reservation does not exist or is no longer active.",
            cut.Find(".alert-danger").TextContent);

        // Back to the list, which no longer contains the cancelled seat.
        Assert.Single(cut.FindAll("table tbody tr"));
        Assert.Contains("Oppenheimer", cut.Find("table tbody tr").TextContent);

        Assert.Equal(
            2, handler.Requests.Count(request => request.Method == HttpMethod.Get));
    }

    [Fact]
    public void ARejectedCancellationShowsTheServerMessage()
    {
        handler.DeleteHandler = _ => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.BadRequest,
            """{"error":"The reservation could not be cancelled."}"""));
        handler.EmailReservationResponses.Enqueue(TwoReservationsJson);

        IRenderedComponent<CancelReservation> cut = RenderPage();
        LookUp(cut, "ada@via.dk");
        SelectFirstReservation(cut);
        cut.Find("button.btn-danger").Click();

        Assert.Contains(
            "The reservation could not be cancelled.",
            cut.Find(".alert-danger").TextContent);

        // The student stays on the confirmation screen and can try again.
        Assert.Contains("Cancel this reservation?", cut.Markup);
    }

    private IRenderedComponent<CancelReservation> RenderPage() =>
        Render<CancelReservation>();

    private static void LookUp(
        IRenderedComponent<CancelReservation> cut,
        string email)
    {
        cut.Find("#studentEmail").Change(email);
        cut.Find("form").Submit();
    }

    /// <summary>
    /// Clicks "Select" on the first row. The API returns the student's
    /// reservations oldest first, so that is reservation 5 (seat A5).
    /// </summary>
    private static void SelectFirstReservation(
        IRenderedComponent<CancelReservation> cut)
    {
        cut.FindAll("button")
            .First(button => button.TextContent.Trim() == "Select")
            .Click();
    }
}
