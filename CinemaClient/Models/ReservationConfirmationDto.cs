namespace CinemaClient.Models;

public class ReservationConfirmationDto
{
    public long Id { get; set; }
    
    public long ScreeningId { get; set; }

    public string SeatNumber { get; set; } = "";
}