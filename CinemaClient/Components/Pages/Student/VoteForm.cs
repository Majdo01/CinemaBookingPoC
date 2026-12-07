using System.ComponentModel.DataAnnotations;

namespace CinemaClient.Components.Pages.Student;

public sealed class VoteForm
{
    [Required(ErrorMessage = "Select the movie you want to vote for.")]
    public long? MovieProposalId { get; set; }

    [Required(ErrorMessage = "Student email is required.")]
    [EmailAddress(ErrorMessage = "Enter a valid student email address.")]
   
    [RegularExpression(@"^[^@\s]+@[^@\s]+\.[^@\s]+$", ErrorMessage = "Enter a valid student email address.")]
    
    [StringLength(255, ErrorMessage = "Student email must be at most 255 characters.")]
    
    public string StudentEmail { get; set; } = string.Empty;
}