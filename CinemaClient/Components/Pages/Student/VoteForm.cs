using System.ComponentModel.DataAnnotations;

namespace CinemaClient.Components.Pages.Student;

/// <summary>
/// The choice a student makes inside one voting session (one screening slot).
/// Every session has its own form instance, so the sessions never share a
/// radio group.
/// </summary>
public sealed class VoteForm
{
    [Required(ErrorMessage = "Select the movie you want to vote for.")]
    public long? MovieProposalId { get; set; }
}
