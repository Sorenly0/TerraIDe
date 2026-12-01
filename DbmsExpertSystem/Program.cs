using DbmsExpertSystem;

var builder = WebApplication.CreateBuilder(args);
var app = builder.Build();
var tree = DecisionTree.Load(Path.Combine(app.Environment.ContentRootPath, "Data", "knowledge.json"));

app.UseDefaultFiles();
app.UseStaticFiles();

app.MapGet("/api/scenarios", () => tree.Scenarios.Select(s => new { s.Id, s.Title, s.Answers }));

app.MapPost("/api/evaluate", (EvaluationRequest request) =>
{
    if (request.Answers is null)
        return Results.BadRequest(new { error = "Передайте массив ответов, пустой для начала опроса." });

    try
    {
        return Results.Ok(tree.Evaluate(request.Answers));
    }
    catch (ArgumentException error)
    {
        return Results.BadRequest(new { error = error.Message });
    }
});

app.Run();
