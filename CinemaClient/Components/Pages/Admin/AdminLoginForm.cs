using System.ComponentModel.DataAnnotations;
namespace CinemaClient.Components.Pages.Admin;

public sealed class AdminLoginForm
{
    [Required(ErrorMessage = "Administrator email is required.")]
    [EmailAddress(ErrorMessage = "Enter a valid email address.")]
    [RegularExpression(
        @"^[^@\s]+@[^@\s]+\.[^@\s]+$",
        ErrorMessage = "Enter a valid email address.")]
    [StringLength(255, ErrorMessage = "The email must be at most 255 characters.")]
    public string Email { get; set; } = string.Empty;

    [Required(ErrorMessage = "Password is required.")]
    [StringLength(100, MinimumLength = 4, ErrorMessage = "The password must be at least 4 characters.")]
    public string Password { get; set; } = string.Empty;
}