using System.ComponentModel.DataAnnotations;

namespace CinemaClient.Components.Pages.Admin;

public class CreateProposalsForm : IValidatableObject
{
    public const int MaxProposals = 3;
    
    [Required(ErrorMessage = "Please choose the screening date and time for the voting session.")]
    public long? ScreeningId { get; set; }
    
    public List<MovieProposalInput> Proposals { get; set; } =
    [
        new MovieProposalInput(),
        new MovieProposalInput(),
        new MovieProposalInput()
    ];
    
    public IEnumerable<ValidationResult> Validate(ValidationContext validationContext)
    {
        if (Proposals.Count > MaxProposals)
        {
            yield return new ValidationResult(
                "A voting session can contain a maximum of three movie proposals. Please remove a proposal before publishing.",
                new[] { nameof(Proposals) });
        }

        for (int index = 0; index < Proposals.Count; index++)
        {
            MovieProposalInput proposal = Proposals[index];

            if (string.IsNullOrWhiteSpace(proposal.MovieTitle))
            {
                yield return new ValidationResult(
                    $"Proposal {index + 1}: the movie title is required.",
                    new[] { nameof(Proposals) });
            }

            if (string.IsNullOrWhiteSpace(proposal.Description))
            {
                yield return new ValidationResult(
                    $"Proposal {index + 1}: the description is required.",
                    new[] { nameof(Proposals) });
            }
        }
    }
}

public class MovieProposalInput
{
    public string? MovieTitle { get; set; }

    public string? Description { get; set; }
}