using System.ComponentModel.DataAnnotations;

namespace CinemaClient.Components.Pages.Admin;

public class CreateProposalsForm : IValidatableObject
{
    public const int MaxProposals = 3;
    public const int MaxTextLength = 255;

    [Required(ErrorMessage = "Please choose the planned date for the voting session.")]
    public DateTime? DateValue { get; set; }

    [Required(ErrorMessage = "Please choose the planned time for the voting session.")]
    public string? Time { get; set; }

    public string Room { get; set; } = "Auditorium 2";

    public List<MovieProposalInput> Proposals { get; set; } =
    [
        new MovieProposalInput(),
        new MovieProposalInput(),
        new MovieProposalInput()
    ];

    public string? StartTimeValue
    {
        get
        {
            if (DateValue is null || string.IsNullOrWhiteSpace(Time))
            {
                return null;
            }

            return DateValue.Value.ToString("yyyy-MM-dd") + "T" + Time;
        }
    }

    public IEnumerable<ValidationResult> Validate(ValidationContext validationContext)
    {
        if (DateValue is null)
        {
            yield return new ValidationResult(
                "Please choose the planned date for the voting session.",
                new[] { nameof(DateValue) });
        }

        if (string.IsNullOrWhiteSpace(Time))
        {
            yield return new ValidationResult(
                "Please choose the planned time for the voting session.",
                new[] { nameof(Time) });
        }

        if (DateValue is not null && !string.IsNullOrWhiteSpace(Time)
            && DateTime.TryParse(
                DateValue.Value.ToString("yyyy-MM-dd") + "T" + Time,
                out DateTime parsed))
        {
            if (parsed <= DateTime.Now.AddHours(24))
            {
                yield return new ValidationResult(
                    "Voting must be published more than 24 hours before the planned screening.",
                    new[] { nameof(DateValue) });
            }
        }

        if (!string.Equals(Room, "Auditorium 2", StringComparison.OrdinalIgnoreCase))
        {
            yield return new ValidationResult(
                "The cinema has only one screening room: Auditorium 2.",
                new[] { nameof(Room) });
        }

        bool anyFilled = Proposals.Any(proposal =>
            proposal.MovieId is not null
            || !string.IsNullOrWhiteSpace(proposal.Description));

        if (!anyFilled)
        {
            yield return new ValidationResult(
                "At least one movie proposal is required.",
                new[] { nameof(Proposals) });
            yield break;
        }

        var selectedMovieIds = new HashSet<long>();
        bool duplicateReported = false;

        for (int index = 0; index < Proposals.Count; index++)
        {
            MovieProposalInput proposal = Proposals[index];

            bool filled = proposal.MovieId is not null
                          || !string.IsNullOrWhiteSpace(proposal.Description);

            if (!filled)
            {
                continue;
            }

            if (proposal.MovieId is not { } movieId || movieId <= 0)
            {
                yield return new ValidationResult(
                    $"Proposal {index + 1}: choose a movie from the catalogue.",
                    new[] { nameof(Proposals) });
            }
            else if (!selectedMovieIds.Add(movieId) && !duplicateReported)
            {
                yield return new ValidationResult(
                    "Each voting session must propose different movies.",
                    new[] { nameof(Proposals) });
                duplicateReported = true;
            }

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
    public long? MovieId { get; set; }
    public string? Description { get; set; }
}