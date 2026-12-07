using System.ComponentModel.DataAnnotations;

namespace CinemaClient.Components.Pages.Admin;

public class CreateProposalsForm : IValidatableObject
{
    public const int MaxProposals = 3;

    // The database column and the API both limit a description to 255
    // characters, so the page rejects an overlong value before sending it.
    public const int MaxTextLength = 255;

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
        if (Proposals.Count != MaxProposals)
        {
            yield return new ValidationResult(
                "Exactly three movie proposals are required.",
                new[] { nameof(Proposals) });
        }

        var selectedMovieIds = new HashSet<long>();
        bool duplicateReported = false;

        for (int index = 0; index < Proposals.Count; index++)
        {
            MovieProposalInput proposal = Proposals[index];

            if (proposal.MovieId is not { } movieId || movieId <= 0)
            {
                yield return new ValidationResult(
                    $"Proposal {index + 1}: choose a movie from the catalogue.",
                    new[] { nameof(Proposals) });
            }
            else if (!selectedMovieIds.Add(movieId) && !duplicateReported)
            {
                yield return new ValidationResult(
                    "Each voting session must propose three different movies.",
                    new[] { nameof(Proposals) });
                duplicateReported = true;
            }

            // The value that is sent is trimmed, so the check uses the trimmed
            // value as well.
            string description = proposal.Description?.Trim() ?? string.Empty;

            if (description.Length == 0)
            {
                yield return new ValidationResult(
                    $"Proposal {index + 1}: the description is required.",
                    new[] { nameof(Proposals) });
            }

            if (description.Length > MaxTextLength)
            {
                yield return new ValidationResult(
                    $"Proposal {index + 1}: the description cannot exceed {MaxTextLength} characters.",
                    new[] { nameof(Proposals) });
            }
        }
    }
}

public class MovieProposalInput
{
    /// <summary>The catalogue movie that is proposed.</summary>
    public long? MovieId { get; set; }

    public string? Description { get; set; }
}
