using CinemaClient.Components;
using CinemaClient.Services;

var builder = WebApplication.CreateBuilder(args);

builder.Services.AddRazorComponents()
    .AddInteractiveServerComponents();

string cinemaApiBaseUrl = builder.Configuration["CinemaApi:BaseUrl"] is { Length: > 0 } configuredUrl
    ? configuredUrl
    : "http://localhost:5287/";

builder.Services.AddHttpClient("CinemaApi", client =>
{
    client.BaseAddress = new Uri(cinemaApiBaseUrl);
});

builder.Services.AddScoped<ReservationConfirmationService>();
builder.Services.AddScoped<AdminSession>();

var app = builder.Build();

if (!app.Environment.IsDevelopment())
{
    app.UseExceptionHandler("/Error", createScopeForErrors: true);
    app.UseHsts();
}

app.UseStatusCodePagesWithReExecute(
    "/not-found",
    createScopeForStatusCodePages: true);

app.UseHttpsRedirection();
app.UseAntiforgery();

app.MapStaticAssets();

app.MapRazorComponents<App>()
    .AddInteractiveServerRenderMode();

app.Run();
