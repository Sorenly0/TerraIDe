namespace DbmsExpertSystem.WeightedGraph;

public sealed class GraphDefinition
{
    public string Title { get; set; } = "";
    public string Model { get; set; } = "";
    public List<GraphInput> Inputs { get; set; } = new();
    public List<GraphNode> Nodes { get; set; } = new();
}

public sealed class GraphInput
{
    public string Id { get; set; } = "";
    public string Title { get; set; } = "";
    public string Meaning { get; set; } = "";
    public string Source { get; set; } = "";
}

public sealed class GraphNode
{
    public string Id { get; set; } = "";
    public string Title { get; set; } = "";
    public string Operation { get; set; } = "";
    public string Category { get; set; } = "";
    public double GroupCoefficient { get; set; } = 1;
    public List<GraphLink> Links { get; set; } = new();
    public string Meaning { get; set; } = "";
    public string CoefficientSource { get; set; } = "";
}

public sealed class GraphLink
{
    public string From { get; set; } = "";
    public double Coefficient { get; set; }
    public string Reason { get; set; } = "";
}

public sealed class ScenarioSet
{
    public List<GraphScenario> Scenarios { get; set; } = new();
}

public sealed class GraphScenario
{
    public string Id { get; set; } = "";
    public string Title { get; set; } = "";
    public string ExpectedLeader { get; set; } = "";
    public string ExpertExpectation { get; set; } = "";
    public Dictionary<string, double> Inputs { get; set; } = new(StringComparer.Ordinal);
}

public sealed class OutputScore
{
    public string Id { get; }
    public string Title { get; }
    public double Value { get; }

    public OutputScore(string id, string title, double value)
    {
        Id = id;
        Title = title;
        Value = value;
    }
}

public sealed class CalculationResult
{
    public GraphScenario Scenario { get; }
    public Dictionary<string, double> Values { get; }
    public List<OutputScore> Outputs { get; }
    public List<OutputScore> Leaders { get; }

    public CalculationResult(GraphScenario scenario, Dictionary<string, double> values,
        List<OutputScore> outputs, List<OutputScore> leaders)
    {
        Scenario = scenario;
        Values = values;
        Outputs = outputs;
        Leaders = leaders;
    }
}
