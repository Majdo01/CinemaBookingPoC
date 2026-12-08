using System.Text.Json.Serialization;

namespace CinemaClient.Models;

public sealed class MovieProposalDto
{
    [JsonPropertyName("id")]
    public long Id { get; set; }
    
    [JsonPropertyName("movieId")]
    public long MovieId { get; set; }
    
    [JsonPropertyName("movieTitle")]
    public string MovieTitle { get; set; } = string.Empty;
    
    [JsonPropertyName("description")]
    public string Description { get; set; } = string.Empty;
    
    [JsonPropertyName("voteCount")]
    public int VoteCount { get; set; }
    
    [JsonPropertyName("status")]
    public string Status { get; set; } = string.Empty;
}