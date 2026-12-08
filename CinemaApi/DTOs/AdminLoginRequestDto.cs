namespace CinemaApi.DTOs;

/// <summary>
/// Body of POST api/auth/login. The password is only ever forwarded to the
/// Cinema application server and is never logged or echoed in a response.
/// </summary>
public sealed record AdminLoginRequestDto(string Email, string Password);
