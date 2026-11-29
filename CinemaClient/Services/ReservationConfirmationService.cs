using System.Net;
using System.Text.Json;
using CinemaClient.Models;

namespace CinemaClient.Services;

public class ReservationConfirmationService
{
    public async Task<ReservationResult> HandleResponseAsync(HttpResponseMessage
        response)
    {
        if (response.IsSuccessStatusCode)
        {
            try
            {

                var confirmation = await response.Content
                    .ReadFromJsonAsync<ReservationConfirmationDto>();

                if (confirmation == null ||
                    confirmation.Id <= 0 ||
                    confirmation.ScreeningId <= 0 ||
                    string.IsNullOrWhiteSpace(confirmation.SeatNumber))
                {
                    return new ReservationResult
                    {
                        IsSuccessful = false,
                        Message = "The server returned invalid reservation details. Please refresh seat availability."
                    };
                }

                return new ReservationResult()
                {
                    IsSuccessful = true,
                    Message = "Reservation confirmed successfully.",
                    Confirmation = confirmation
                };

            }

            catch (JsonException)
            {
                return new ReservationResult()
                {
                    IsSuccessful = false,
                    Message = "The reservation could not be verified. Please refresh seat availability."
                };
            }

            catch (HttpRequestException)
            {
                return new ReservationResult()
                {
                    IsSuccessful = false,
                    Message = "Unable to read the reservation. Please refresh seat availability."
                };
            }
        }

        string message = response.StatusCode switch
        {
            HttpStatusCode.BadRequest =>
                "Invalid reservation details.",

            HttpStatusCode.Conflict =>
                "This seat is already reserved. Please select another seat.",

            HttpStatusCode.NotFound =>
                "The requested screening or reservation resource could not be found.",

            HttpStatusCode.Unauthorized =>
                "Please log in to reserve a seat.",

            HttpStatusCode.Forbidden =>
                "You do not have permission to reserve this seat.",

            HttpStatusCode.ServiceUnavailable =>
                "The reservation service is currently unavailable.",

            _ => "The reservation could not be confirmed. Please refresh seat availability."

        };
        return new ReservationResult()
        {
            IsSuccessful = false,
            Message = message
        };
    }
}