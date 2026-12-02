using DbmsExpertSystem;
using DbmsExpertSystem.WeightedGraph;

var builder = WebApplication.CreateBuilder(args);
var app = builder.Build();
var dataDirectory = Path.Combine(app.Environment.ContentRootPath, "Data");
var tree = DecisionTree.Load(Path.Combine(dataDirectory, "knowledge.json"));
var weightedGraph = GraphRepository.LoadGraph(Path.Combine(dataDirectory, "weighted-graph.json"));
var calculator = new GraphCalculator(weightedGraph);
var weightedScenarios = GraphRepository.LoadScenarios(Path.Combine(dataDirectory, "weighted-scenarios.json"));
var weightedResults = weightedScenarios.Scenarios.Select(calculator.Calculate).ToArray();

app.UseDefaultFiles();
app.UseStaticFiles();

app.MapGet("/api/scenarios", () => tree.Scenarios.Select(s => new { s.Id, s.Title, s.Answers }));
app.MapGet("/api/graph/tree", () => new { tree.Root, tree.Questions, tree.Outcomes, tree.Products });
app.MapGet("/api/graph/weighted", () => new { Graph = weightedGraph, Results = weightedResults });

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
