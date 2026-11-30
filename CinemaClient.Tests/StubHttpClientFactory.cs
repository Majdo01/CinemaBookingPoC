namespace CinemaClient.Tests;

internal sealed class StubHttpClientFactory : IHttpClientFactory
{
    private readonly HttpClient client;

    public StubHttpClientFactory(HttpMessageHandler handler)
    {
        client = new HttpClient(handler)
        {
            BaseAddress = new Uri("http://localhost/")
        };
    }

    public HttpClient CreateClient(string name) => client;
}
