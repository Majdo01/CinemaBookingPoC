using System.ComponentModel.DataAnnotations;

namespace CinemaClient.Models;

/// <summary>
/// Student details entered on the Reserve a seat page. The seat itself is
/// selected on the seat map, so it is not part of this model.
/// </summary>
public sealed class ReservationFormModel
{
    [Required(ErrorMessage = "First name is required.")]
    [StringLength(255, ErrorMessage = "First name must be at most 255 characters.")]
    public string FirstName { get; set; } = string.Empty;

    [Required(ErrorMessage = "Last name is required.")]
    [StringLength(255, ErrorMessage = "Last name must be at most 255 characters.")]
    public string LastName { get; set; } = string.Empty;

    [Required(ErrorMessage = "Student email is required.")]
    [EmailAddress(ErrorMessage = "Enter a valid student email address.")]
    // Same rule as the API and the Java server: an address needs a dot in the
    // domain, which the lenient EmailAddressAttribute alone does not require.
    [RegularExpression(
        @"^[^@\s]+@[^@\s]+\.[^@\s]+$",
        ErrorMessage = "Enter a valid student email address.")]
    [StringLength(255, ErrorMessage = "Student email must be at most 255 characters.")]
    public string StudentEmail { get; set; } = string.Empty;
}
