using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using CinemaClient.Models;

namespace CinemaClient.Services;

public class ReservationConfirmationService
{
    public async Task<ReservationResult> HandleResponseAsync(
        HttpResponseMessage response)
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

                return new ReservationResult
                {
                    IsSuccessful = true,
                    Message = "Reservation confirmed successfully.",
                    Confirmation = confirmation
                };
            }
            catch (JsonException)
            {
                return new ReservationResult
                {
                    IsSuccessful = false,
                    Message = "The reservation could not be verified. Please refresh seat availability."
                };
            }
            catch (HttpRequestException)
            {
                return new ReservationResult
                {
                    IsSuccessful = false,
                    Message = "Unable to read the reservation. Please refresh seat availability."
                };
            }
        }

        string? serverMessage = await ReadErrorAsync(response);

        string message = response.StatusCode switch
        {
            HttpStatusCode.BadRequest =>
                serverMessage ?? "Invalid reservation details.",

            HttpStatusCode.Conflict =>
                serverMessage ?? "The reservation conflicts with an existing reservation.",

            HttpStatusCode.NotFound =>
                serverMessage ?? "This screening is no longer available.",

            HttpStatusCode.Unauthorized =>
                "Please log in to reserve a seat.",

            HttpStatusCode.Forbidden =>
                "You do not have permission to reserve this seat.",

            HttpStatusCode.ServiceUnavailable =>
                "The reservation service is currently unavailable.",

            _ => "The reservation could not be confirmed. Please refresh seat availability."
        };

        return new ReservationResult
        {
            IsSuccessful = false,
            Message = message
        };
    }

    private static async Task<string?> ReadErrorAsync(
        HttpResponseMessage response)
    {
        try
        {
            var error = await response.Content
                .ReadFromJsonAsync<ApiError>();

            return string.IsNullOrWhiteSpace(error?.Error)
                ? null
                : error.Error;
        }
        catch (JsonException)
        {
            return null;
        }
        catch (HttpRequestException)
        {
            return null;
        }
    }

    private class ApiError
    {
        public string? Error { get; set; }
    }
}