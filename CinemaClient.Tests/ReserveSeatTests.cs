using System.Net;
using System.Text.Json;
using Bunit;
using CinemaClient.Components.Pages.Student;
using CinemaClient.Services;
using Microsoft.Extensions.DependencyInjection;

namespace CinemaClient.Tests;

public class ReserveSeatTests : BunitContext
{
    private const string ScreeningsJson =
        """
        [{"id":5,"movieTitle":"Dune: Part Two","startTime":"2030-06-15T19:30:00","room":"Sal 1"}]
        """;

    private const string SeatA1ReservedJson =
        """
        [{"id":1,"screeningId":5,"seatNumber":"A1","firstName":"Ada","lastName":"Lovelace","studentEmail":"ada@via.dk"}]
        """;

    private readonly StubHttpHandler handler = new();

    public ReserveSeatTests()
    {
        handler.ScreeningsJson = ScreeningsJson;

        Services.AddSingleton<IHttpClientFactory>(
            new StubHttpClientFactory(handler));
        Services.AddScoped<ReservationConfirmationService>();
    }

    [Fact]
    public void ShowsScreeningDetailsAndMarksReservedSeats()
    {
        handler.ReservationResponses.Enqueue(SeatA1ReservedJson);

        IRenderedComponent<ReserveSeat> cut = RenderPage();

        Assert.Contains("Dune: Part Two", cut.Find("h2").TextContent);
        // 10 rows of 12 seats.
        Assert.Equal(120, cut.FindAll("button.seat").Count);
        Assert.Single(cut.FindAll("button.seat-taken"));
        Assert.True(cut.FindAll(".seat")[0].HasAttribute("disabled"));
    }

    [Fact]
    public void SelectingAnotherSeatMovesTheSelection()
    {
        IRenderedComponent<ReserveSeat> cut = RenderPage();

        cut.FindAll("button.seat")[1].Click();
        Assert.Single(cut.FindAll("button.seat-selected"));
        Assert.Contains("A2", cut.Find(".alert-info").TextContent);

        cut.FindAll("button.seat")[2].Click();
        Assert.Single(cut.FindAll("button.seat-selected"));
        Assert.Contains("A3", cut.Find(".alert-info").TextContent);
    }

    [Fact]
    public void SubmittingWithoutStudentDetailsShowsValidationMessages()
    {
        IRenderedComponent<ReserveSeat> cut = RenderPage();
        cut.FindAll("button.seat")[1].Click();

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("First name is required.", cut.Markup);
        Assert.Contains("Last name is required.", cut.Markup);
        Assert.Contains("Student email is required.", cut.Markup);
    }

    [Fact]
    public void SubmittingAnInvalidEmailShowsAValidationMessage()
    {
        IRenderedComponent<ReserveSeat> cut = RenderPage();
        cut.FindAll("button.seat")[1].Click();

        cut.Find("#firstName").Change("Ada");
        cut.Find("#lastName").Change("Lovelace");
        cut.Find("#studentEmail").Change("ada@via");

        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains("Enter a valid student email address.", cut.Markup);
    }

    [Fact]
    public void SubmittingWithoutASeatDoesNotCallTheApi()
    {
        IRenderedComponent<ReserveSeat> cut = RenderPage();

        FillStudentDetails(cut);
        cut.Find("form").Submit();

        Assert.Equal(0, handler.PostCount);
        Assert.Contains(
            "Select an available seat",
            cut.Find(".alert-danger").TextContent);
    }

    [Fact]
    public void SuccessfulReservationPostsTheStudentAndTheSelectedSeat()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Created,
            """
            {"id":77,"screeningId":5,"seatNumber":"A2","firstName":"Ada","lastName":"Lovelace","studentEmail":"ada@via.dk"}
            """));

        IRenderedComponent<ReserveSeat> cut = RenderPage();

        FillStudentDetails(cut);
        cut.FindAll("button.seat")[1].Click();
        cut.Find("form").Submit();

        Assert.Equal(1, handler.PostCount);

        (HttpMethod _, string path, string? body) = handler.Requests
            .Single(request => request.Method == HttpMethod.Post);
        Assert.Equal("/api/screenings/5/reservations", path);

        using JsonDocument json = JsonDocument.Parse(body!);
        Assert.Equal("Ada", json.RootElement.GetProperty("firstName").GetString());
        Assert.Equal("Lovelace", json.RootElement.GetProperty("lastName").GetString());
        Assert.Equal("ada@via.dk", json.RootElement.GetProperty("studentEmail").GetString());
        Assert.Equal("A2", json.RootElement.GetProperty("seatNumber").GetString());

        // The confirmation panel lists the student and the seat in their own rows.
        string confirmation = cut.Find(".alert-success").TextContent;
        Assert.Contains("Reservation confirmed!", confirmation);
        Assert.Contains("Ada Lovelace", confirmation);
        Assert.Contains("Seat: A2", confirmation);
        Assert.Empty(cut.FindAll("button.seat-selected"));
    }

    [Fact]
    public void ConflictShowsTheServerMessageAndRefreshesTheSeatMap()
    {
        handler.ReservationResponses.Enqueue("[]");
        handler.ReservationResponses.Enqueue(
            """
            [{"id":9,"screeningId":5,"seatNumber":"A2","firstName":"Grace","lastName":"Hopper","studentEmail":"grace@via.dk"}]
            """);
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Conflict,
            """{"error":"Seat A2 is already reserved for this screening."}"""));

        IRenderedComponent<ReserveSeat> cut = RenderPage();

        FillStudentDetails(cut);
        cut.FindAll("button.seat")[1].Click();
        cut.Find("form").Submit();

        Assert.Contains(
            "Seat A2 is already reserved for this screening.",
            cut.Find(".alert-danger").TextContent);
        Assert.Single(cut.FindAll("button.seat-taken"));
        Assert.True(cut.FindAll("button.seat")[1].HasAttribute("disabled"));
        Assert.Empty(cut.FindAll("button.seat-selected"));
    }

    [Fact]
    public void StudentWhoAlreadyReservedSeesTheConflictMessage()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Conflict,
            """{"error":"The student ada@via.dk already has a reservation for this screening."}"""));

        IRenderedComponent<ReserveSeat> cut = RenderPage();

        FillStudentDetails(cut);
        cut.FindAll("button.seat")[1].Click();
        cut.Find("form").Submit();

        Assert.Contains(
            "already has a reservation for this screening",
            cut.Find(".alert-danger").TextContent);
    }

    [Fact]
    public void ScreeningThatAlreadyStartedShowsTheReservationsClosedMessage()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.Conflict,
            """{"error":"Reservations are closed because the screening has already started or passed."}"""));

        IRenderedComponent<ReserveSeat> cut = RenderPage();

        FillStudentDetails(cut);
        cut.FindAll("button.seat")[1].Click();
        cut.Find("form").Submit();

        Assert.Contains(
            "Reservations are closed because the screening has already started or passed.",
            cut.Find(".alert-danger").TextContent);
    }

    [Fact]
    public void UnavailableServerShowsAFriendlyMessage()
    {
        handler.PostHandler = (_, _) => Task.FromResult(StubHttpHandler.Json(
            HttpStatusCode.ServiceUnavailable,
            """{"error":"The Cinema application server is unavailable."}"""));

        IRenderedComponent<ReserveSeat> cut = RenderPage();

        FillStudentDetails(cut);
        cut.FindAll("button.seat")[1].Click();
        cut.Find("form").Submit();

        Assert.Contains(
            "unavailable",
            cut.Find(".alert-danger").TextContent);
    }

    [Fact]
    public void MissingScreeningIsReportedOnThePage()
    {
        handler.ScreeningsJson = "[]";

        IRenderedComponent<ReserveSeat> cut = Render<ReserveSeat>(
            parameters => parameters.Add(component => component.ScreeningId, 5L));

        cut.WaitForState(() => cut.Markup.Contains("no longer available"));
        Assert.Contains("no longer available", cut.Markup);
    }

    [Fact]
    public async Task SubmittingTwiceWhileTheRequestRunsCreatesOnlyOneReservation()
    {
        var gate = new TaskCompletionSource<HttpResponseMessage>(
            TaskCreationOptions.RunContinuationsAsynchronously);
        handler.PostHandler = (_, _) => gate.Task;

        IRenderedComponent<ReserveSeat> cut = RenderPage();

        FillStudentDetails(cut);
        cut.FindAll("button.seat")[1].Click();

        var form = cut.Find("form");

        Task firstSubmit = Task.Run(() => form.Submit());
        Assert.True(
            SpinWait.SpinUntil(() => handler.PostCount >= 1, TimeSpan.FromSeconds(5)),
            "the first submit should have reached the API");

        // A second click while the first request is still running.
        form.Submit();

        Assert.Equal(1, handler.PostCount);

        gate.SetResult(StubHttpHandler.Json(HttpStatusCode.Created, """{"id":77}"""));
        await firstSubmit;

        Assert.Equal(1, handler.PostCount);
    }

    private IRenderedComponent<ReserveSeat> RenderPage()
    {
        IRenderedComponent<ReserveSeat> cut = Render<ReserveSeat>(
            parameters => parameters.Add(component => component.ScreeningId, 5L));

        cut.WaitForState(() => cut.FindAll("button.seat").Count == 120);
        return cut;
    }

    private static void FillStudentDetails(IRenderedComponent<ReserveSeat> cut)
    {
        cut.Find("#firstName").Change("Ada");
        cut.Find("#lastName").Change("Lovelace");
        cut.Find("#studentEmail").Change("ada@via.dk");
    }
}
