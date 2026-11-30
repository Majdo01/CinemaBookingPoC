namespace CinemaClient.Models;

public class ReservationConfirmationDto
{
    public long Id { get; set; }
    
    public long ScreeningId { get; set; }

    public string SeatNumber { get; set; } = "";
    
    public string FirstName { get; set; } = "";

    public string LastName { get; set; } = "";

    public string StudentEmail { get; set; } = "";
}