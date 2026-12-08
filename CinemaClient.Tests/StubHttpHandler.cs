using System.Net;
using System.Text;

namespace CinemaClient.Tests;

/// <summary>
/// Records every request the page sends and answers it from the test's
/// configuration. No Cinema API and no network are involved.
/// </summary>
internal sealed class StubHttpHandler : HttpMessageHandler
{
    private readonly List<(HttpMethod Method, string Path, string? Body)> requests = new();
    private string lastReservationResponse = "[]";
    private string lastEmailReservationResponse = "[]";

    public IReadOnlyList<(HttpMethod Method, string Path, string? Body)> Requests =>
        requests;

    /// <summary>
    /// The bearer token of every request, in order, so a test can prove that an
    /// administrator page sends the signed-in token and a student page does not.
    /// </summary>
    public List<string?> AuthorizationTokens { get; } = new();

    public int PostCount =>
        requests.Count(request => request.Method == HttpMethod.Post);

    public int DeleteCount =>
        requests.Count(request => request.Method == HttpMethod.Delete);

    /// <summary>Answers for GET .../reservations, consumed one per call.</summary>
    public Queue<string> ReservationResponses { get; } = new();

    /// <summary>
    /// Answers for GET api/reservations/{email}, consumed one per call.
    /// </summary>
    public Queue<string> EmailReservationResponses { get; } = new();

    public string ScreeningsJson { get; set; } = "[]";

    public string MoviesJson { get; set; } = "[]";

    public string VotingSessionsJson { get; set; } = "[]";

    public Func<HttpRequestMessage, string?, Task<HttpResponseMessage>>? PostHandler
        { get; set; }

    public Func<HttpRequestMessage, Task<HttpResponseMessage>>? DeleteHandler
        { get; set; }

    public Func<HttpRequestMessage, Task<HttpResponseMessage>>? EmailHandler
        { get; set; }

    protected override async Task<HttpResponseMessage> SendAsync(
        HttpRequestMessage request,
        CancellationToken cancellationToken)
    {
        string body = request.Content is null
            ? string.Empty
            : await request.Content.ReadAsStringAsync(cancellationToken);
        string path = request.RequestUri?.PathAndQuery ?? string.Empty;

        requests.Add((request.Method, path, body));
        AuthorizationTokens.Add(request.Headers.Authorization?.Parameter);

        if (request.Method == HttpMethod.Post)
        {
            if (PostHandler is null)
            {
                throw new InvalidOperationException("No POST handler was configured.");
            }

            return await PostHandler(request, body);
        }

        if (request.Method == HttpMethod.Delete)
        {
            if (DeleteHandler is null)
            {
                throw new InvalidOperationException("No DELETE handler was configured.");
            }

            return await DeleteHandler(request);
        }

        if (path.StartsWith("/api/reservations", StringComparison.Ordinal))
        {
            if (EmailHandler is not null)
            {
                return await EmailHandler(request);
            }

            if (EmailReservationResponses.Count > 0)
            {
                lastEmailReservationResponse = EmailReservationResponses.Dequeue();
            }

            return Json(HttpStatusCode.OK, lastEmailReservationResponse);
        }

        if (path.StartsWith("/api/movies", StringComparison.Ordinal))
        {
            return Json(HttpStatusCode.OK, MoviesJson);
        }

        if (path.StartsWith("/api/voting-sessions", StringComparison.Ordinal))
        {
            return Json(HttpStatusCode.OK, VotingSessionsJson);
        }

        if (path.EndsWith("/reservations", StringComparison.Ordinal))
        {
            if (ReservationResponses.Count > 0)
            {
                lastReservationResponse = ReservationResponses.Dequeue();
            }

            return Json(HttpStatusCode.OK, lastReservationResponse);
        }

        return Json(HttpStatusCode.OK, ScreeningsJson);
    }

    public static HttpResponseMessage Json(HttpStatusCode status, string body) =>
        new(status)
        {
            Content = new StringContent(body, Encoding.UTF8, "application/json")
        };
}
