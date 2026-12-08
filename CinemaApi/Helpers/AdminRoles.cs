namespace CinemaApi.Helpers;

/// <summary>
/// The roles this API knows. Only administrators authenticate: students stay
/// anonymous, so there is deliberately no student role here.
/// </summary>
public static class AdminRoles
{
    /// <summary>The role claim an administrator's JWT carries.</summary>
    public const string Admin = "ADMIN";
}
