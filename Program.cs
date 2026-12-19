using System.Collections.Concurrent;
using System.Text.Json.Serialization;

var builder = WebApplication.CreateBuilder(args);

builder.Services.AddCors(options =>
{
    options.AddDefaultPolicy(policy =>
        policy.AllowAnyOrigin()
              .AllowAnyHeader()
              .AllowAnyMethod());
});

var app = builder.Build();

app.UseCors();
app.UseDefaultFiles();
app.UseStaticFiles();

// Seed button definitions returned by GET /api/buttons
var buttonDefinitions = new List<ButtonDefinition>
{
    new("btn-checkin", "Check In", "Attendance", "#2563eb", "Log arrival or start of shift"),
    new("btn-break", "Take Break", "Attendance", "#0d9488", "Pause current active session"),
    new("btn-focus", "Start Focus", "Workflow", "#7c3aed", "Enter 25-minute deep work block"),
    new("btn-deploy", "Trigger Deploy", "Operations", "#ea580c", "Dispatch release pipeline signal"),
    new("btn-incident", "Flag Incident", "Operations", "#dc2626", "Record an urgent issue timestamp"),
    new("btn-handoff", "Shift Handoff", "Workflow", "#4f46e5", "Mark task queue ready for next owner"),
    new("btn-qa", "QA Approved", "Quality", "#16a34a", "Confirm verification checks passed"),
    new("btn-checkout", "Check Out", "Attendance", "#475569", "Wrap up session and record exit")
};

var tapEvents = new ConcurrentQueue<TapEventRecord>();
const int MaxStoredTaps = 100;

// 1) Returns the collection of button definitions
app.MapGet("/api/buttons", () =>
{
    return Results.Ok(buttonDefinitions);
});

// 3) Accepts timestamp and button label text when a button is tapped
app.MapPost("/api/buttons", (TapPayload payload) =>
{
    if (string.IsNullOrWhiteSpace(payload.Label))
    {
        return Results.BadRequest(new { error = "Button 'label' is required." });
    }

    if (string.IsNullOrWhiteSpace(payload.Timestamp))
    {
        return Results.BadRequest(new { error = "Tap 'timestamp' is required." });
    }

    var record = new TapEventRecord(
        Id: Guid.NewGuid().ToString("N")[..8],
        Label: payload.Label.Trim(),
        Timestamp: payload.Timestamp.Trim(),
        ReceivedAt: DateTimeOffset.UtcNow.ToString("O")
    );

    tapEvents.Enqueue(record);
    while (tapEvents.Count > MaxStoredTaps && tapEvents.TryDequeue(out _)) { }

    app.Logger.LogInformation("Button tapped: {Label} at {Timestamp}", record.Label, record.Timestamp);

    return Results.Created($"/api/taps/{record.Id}", record);
});

// Optional inspection endpoint for recorded tap events
app.MapGet("/api/taps", () =>
{
    return Results.Ok(tapEvents.Reverse().ToArray());
});

app.MapDelete("/api/taps", () =>
{
    while (tapEvents.TryDequeue(out _)) { }
    return Results.NoContent();
});

app.Run();

public record ButtonDefinition(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("label")] string Label,
    [property: JsonPropertyName("category")] string Category,
    [property: JsonPropertyName("color")] string Color,
    [property: JsonPropertyName("description")] string Description
);

public record TapPayload(
    [property: JsonPropertyName("timestamp")] string Timestamp,
    [property: JsonPropertyName("label")] string Label
);

public record TapEventRecord(
    [property: JsonPropertyName("id")] string Id,
    [property: JsonPropertyName("label")] string Label,
    [property: JsonPropertyName("timestamp")] string Timestamp,
    [property: JsonPropertyName("receivedAt")] string ReceivedAt
);
