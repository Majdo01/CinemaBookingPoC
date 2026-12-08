namespace CinemaClient.Services;

/// <summary>
/// The signed-in administrator of one Blazor Server circuit.
///
/// <para>The token is kept in memory on the server only. It is never written to
/// browser storage, a cookie or the URL, so no script in the page can read it
/// and it disappears with the circuit (closing the tab or reloading the page
/// signs the administrator out). That is the secure choice for the interactive
/// server hosting model: the browser only holds the Blazor connection, and every
/// Cinema API call that needs the token is made from the server.</para>
/// </summary>
public class AdminSession
{
    public string? Email { get; private set; }

    public string? Token { get; private set; }

    public DateTimeOffset? ExpiresAt { get; private set; }

    /// <summary>
    /// True only while a token is held and has not expired, so an access token
    /// that ran out during a long session is never used again.
    /// </summary>
    public bool IsSignedIn =>
        !string.IsNullOrWhiteSpace(Token)
        && ExpiresAt is { } expiresAt
        && expiresAt > DateTimeOffset.UtcNow;

    /// <summary>Raised after sign-in and sign-out so the navigation can update.</summary>
    public event Action? Changed;

    public void SignIn(string email, string token, DateTimeOffset expiresAt)
    {
        Email = email;
        Token = token;
        ExpiresAt = expiresAt;

        Changed?.Invoke();
    }

    public void SignOut()
    {
        if (Email is null && Token is null && ExpiresAt is null)
        {
            return;
        }

        Email = null;
        Token = null;
        ExpiresAt = null;

        Changed?.Invoke();
    }
}
