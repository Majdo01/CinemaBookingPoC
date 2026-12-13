using System.Globalization;
using System.Text.Json.Serialization;

namespace CinemaClient.Models;

public sealed class VotingSessionDto
{
    [JsonPropertyName("id")]
    public long Id { get; set; }
    
    [JsonPropertyName("screeningId")]
    public long ScreeningId { get; set; }

    [JsonPropertyName("winnerProposalId")]
    public long WinnerProposalId { get; set; }

    [JsonPropertyName("winnerMovieId")]
    public long WinnerMovieId { get; set; }

    [JsonPropertyName("winnerMovieTitle")]
    public string WinnerMovieTitle { get; set; } = string.Empty;
    
    [JsonPropertyName("startTime")] 
    public string StartTime { get; set; } = string.Empty;

    [JsonPropertyName("room")] 
    public string Room { get; set; } = string.Empty;

    [JsonPropertyName("status")] 
    public string Status { get; set; } = string.Empty;

    [JsonPropertyName("proposals")] 
    public List<MovieProposalDto> Proposals { get; set; } = new();

    public string DisplayDate => ScreeningDto.FormatDate(StartTime);

    public string DisplayTime => ScreeningDto.FormatTime(StartTime);
    
    public bool IsOpen => string.Equals(Status, "OPEN", StringComparison.OrdinalIgnoreCase);

    public int VoteTotal => Proposals.Sum(proposal => proposal.VoteCount);

    public DateTime StartTimeValue =>
        DateTime.TryParse(StartTime, CultureInfo.InvariantCulture, DateTimeStyles.None, out DateTime parsed)
            ? parsed
            : DateTime.MinValue;

}