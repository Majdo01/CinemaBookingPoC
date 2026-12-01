using Cinema.Grpc;
using CinemaApi.Services;

namespace CinemaApi.Tests;

/// <summary>
/// Stand-in for the reservation gRPC service: lets each test decide what the
/// service returns or throws, so no running Java server is required.
/// </summary>
internal sealed class FakeReservationService : IReservationService
{
    public Func<CreateReservationRequest, CancellationToken, Task<CreateReservationResponse>>?
        CreateHandler { get; set; }

    public Func<ReservedSeatsRequest, CancellationToken, Task<ReservedSeatsResponse>>?
        GetHandler { get; set; }

    public Func<GetReservationsByEmailRequest, CancellationToken, Task<GetReservationsByEmailResponse>>?
        GetByEmailHandler { get; set; }

    public Func<CancelReservationRequest, CancellationToken, Task<CancelReservationResponse>>?
        CancelHandler { get; set; }

    public int CreateCalls { get; private set; }

    public int GetCalls { get; private set; }

    public int GetByEmailCalls { get; private set; }

    public int CancelCalls { get; private set; }

    public CreateReservationRequest? LastCreateRequest { get; private set; }

    public ReservedSeatsRequest? LastGetRequest { get; private set; }

    public GetReservationsByEmailRequest? LastGetByEmailRequest { get; private set; }

    public CancelReservationRequest? LastCancelRequest { get; private set; }

    public Task<CreateReservationResponse> CreateReservationAsync(
        CreateReservationRequest request,
        CancellationToken cancellationToken = default)
    {
        CreateCalls++;
        LastCreateRequest = request;

        if (CreateHandler is null)
        {
            throw new InvalidOperationException("No create handler was configured.");
        }

        return CreateHandler(request, cancellationToken);
    }

    public Task<ReservedSeatsResponse> GetReservedSeatsAsync(
        ReservedSeatsRequest request,
        CancellationToken cancellationToken = default)
    {
        GetCalls++;
        LastGetRequest = request;

        if (GetHandler is null)
        {
            throw new InvalidOperationException("No get handler was configured.");
        }

        return GetHandler(request, cancellationToken);
    }

    public Task<GetReservationsByEmailResponse> GetReservationsByEmailAsync(
        GetReservationsByEmailRequest request,
        CancellationToken cancellationToken = default)
    {
        GetByEmailCalls++;
        LastGetByEmailRequest = request;

        if (GetByEmailHandler is null)
        {
            throw new InvalidOperationException(
                "No get-by-email handler was configured.");
        }

        return GetByEmailHandler(request, cancellationToken);
    }

    public Task<CancelReservationResponse> CancelReservationAsync(
        CancelReservationRequest request,
        CancellationToken cancellationToken = default)
    {
        CancelCalls++;
        LastCancelRequest = request;

        if (CancelHandler is null)
        {
            throw new InvalidOperationException("No cancel handler was configured.");
        }

        return CancelHandler(request, cancellationToken);
    }
}
