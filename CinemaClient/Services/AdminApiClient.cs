using System.Net.Http.Headers;

namespace CinemaClient.Services;

/// <summary>
/// Creates the Cinema API client the administrator pages use.
///
/// <para>Every call is made from the Blazor server, so the bearer token is
/// attached here and never reaches the browser. When nobody is signed in the
/// client carries no token and the API answers 401, which is exactly what the
/// pages report.</para>
/// </summary>
public sealed class AdminApiClient
{
    private readonly IHttpClientFactory httpClientFactory;
    private readonly AdminSession session;

    public AdminApiClient(
        IHttpClientFactory httpClientFactory,
        AdminSession session)
    {
        this.httpClientFactory = httpClientFactory;
        this.session = session;
    }

    public HttpClient CreateClient()
    {
        HttpClient client = httpClientFactory.CreateClient("CinemaApi");

        if (session.Token is { Length: > 0 } token)
        {
            client.DefaultRequestHeaders.Authorization =
                new AuthenticationHeaderValue("Bearer", token);
        }

        return client;
    }
}
