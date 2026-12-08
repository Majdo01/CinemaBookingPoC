namespace CinemaClient.Services;

public class AdminSession
{
    public string? Email { get; private set; }
    public string? Token { get; private set; }
    public bool IsSignedIn => !string.IsNullOrWhiteSpace(Token);

    public void SignIn(string email, string token)
    {
        Email = email;
        Token = token;
    }

    public void SignOut()
    {
        Email = null;
        Token = null;
    }
}