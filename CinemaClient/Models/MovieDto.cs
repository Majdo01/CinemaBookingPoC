using System.Text.Json.Serialization;

namespace CinemaClient.Models;

/// <summary>One movie from the catalogue stored in the database.</summary>
public sealed class MovieDto
{
    [JsonPropertyName("id")]
    public long Id { get; set; }

    [JsonPropertyName("title")]
    public string Title { get; set; } = string.Empty;
}
