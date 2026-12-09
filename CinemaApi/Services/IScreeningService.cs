using Cinema.Grpc;

namespace CinemaApi.Services;

public interface IScreeningService
{
    Task<ScreeningList> GetScreeningsAsync(
        CancellationToken cancellationToken = default);

    Task<CreateScreeningResponse> CreateScreeningAsync(
        CreateScreeningRequest request,
        CancellationToken cancellationToken = default);
    
    Task<UpdateScreeningResponse> UpdateScreeningAsync(
        UpdateScreeningRequest request,
        CancellationToken cancellationToken = default);
    
    Task<CancelScreeningResponse> CancelScreeningAsync(
        CancelScreeningRequest request,
        CancellationToken cancellationToken = default);
}
