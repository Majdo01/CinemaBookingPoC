using System.Text.Json.Serialization;

namespace CinemaClient.Models;

public sealed class VotingSessionDto
{
    [JsonPropertyName("id")]
    public long Id { get; set; }
    
    [JsonPropertyName("screeningId")]
    public long ScreeningId { get; set; }
    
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
}