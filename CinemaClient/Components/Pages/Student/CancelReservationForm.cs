using System.ComponentModel.DataAnnotations;

namespace CinemaClient.Components.Pages.Student;

public class CancelReservationForm
{
    [Required(ErrorMessage = "Please enter the email address you have used for the reservation.")]
    [EmailAddress(ErrorMessage = "Please enter a valid email address.")]
    // Same rule as the API and the Java server: an address needs a dot in the
    // domain, which the lenient EmailAddressAttribute alone does not require.
    [RegularExpression(
        @"^[^@\s]+@[^@\s]+\.[^@\s]+$",
        ErrorMessage = "Please enter a valid email address.")]
    [StringLength(255, ErrorMessage = "The email address is too long.")]
    public string? StudentEmail { get; set; }
}