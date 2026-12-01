using System.Text.Json.Serialization;

namespace CinemaClient.Models;

public class StudentReservationDto
{
    [JsonPropertyName("id")]
    public long Id { get; set; }
    
    [JsonPropertyName("screeningId")]
    public long ScreeningId { get; set; } 
    
    [JsonPropertyName("seatNumber")]
    public string SeatNumber { get; set; } = string.Empty;
    
    [JsonPropertyName("firstName")]
    public string FirstName { get; set; } = string.Empty;
   
    [JsonPropertyName("lastName")]
    public string LastName { get; set; } = string.Empty;
    
    [JsonPropertyName("studentEmail")]
    public string StudentEmail { get; set; } = string.Empty;
    
    [JsonPropertyName("movieTitle")]
    public string MovieTitle { get; set; } = string.Empty;
    
    [JsonPropertyName("startTime")]
    public string StartTime { get; set; } = string.Empty;
    
    [JsonPropertyName("room")]
    public string Room { get; set; } = string.Empty;
    
    public string DisplayDate => ScreeningDto.FormatDate(StartTime);
    public string DisplayTime => ScreeningDto.FormatTime(StartTime);
}