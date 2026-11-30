namespace CinemaClient.Models;

public class ReservationResult
{
    public bool IsSuccessful { get; set; }
    
    public string Message { get; set; } = "";
    
    public ReservationConfirmationDto? Confirmation { get; set; }
}