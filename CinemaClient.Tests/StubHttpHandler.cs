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

    public IReadOnlyList<(HttpMethod Method, string Path, string? Body)> Requests =>
        requests;

    public int PostCount =>
        requests.Count(request => request.Method == HttpMethod.Post);

    /// <summary>Answers for GET .../reservations, consumed one per call.</summary>
    public Queue<string> ReservationResponses { get; } = new();

    public string ScreeningsJson { get; set; } = "[]";

    public Func<HttpRequestMessage, string?, Task<HttpResponseMessage>>? PostHandler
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

        if (request.Method == HttpMethod.Post)
        {
            if (PostHandler is null)
            {
                throw new InvalidOperationException("No POST handler was configured.");
            }

            return await PostHandler(request, body);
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
