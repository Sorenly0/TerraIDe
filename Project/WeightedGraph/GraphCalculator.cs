namespace DbmsExpertSystem.WeightedGraph;

public sealed class GraphCalculator
{
    private readonly GraphDefinition graph;
    private readonly List<GraphNode> order;

    public GraphCalculator(GraphDefinition graph)
    {
        this.graph = graph;
        order = GraphRepository.ValidateGraph(graph);
    }

    public static double Single(double value, double coefficient)
    {
        return coefficient * value;
    }

    public static double And(double coefficient, params double[] values)
    {
        return coefficient * values.Min();
    }

    public static double Or(params double[] influences)
    {
        double remaining = 1;
        foreach (double influence in influences)
            remaining *= 1 - influence;
        return 1 - remaining;
    }

    public CalculationResult Calculate(GraphScenario scenario)
    {
        Dictionary<string, double> values = new(StringComparer.Ordinal);
        HashSet<string> allowedIds = new(graph.Inputs.Select(input => input.Id), StringComparer.Ordinal);

        foreach (string key in scenario.Inputs.Keys)
        {
            if (!allowedIds.Contains(key))
                throw new InvalidDataException("Неизвестный вход сценария: " + key);
        }

        foreach (GraphInput input in graph.Inputs)
        {
            if (!scenario.Inputs.TryGetValue(input.Id, out double value))
                throw new InvalidDataException("Не указан вход " + input.Id + " в сценарии " + scenario.Id);

            if (!double.IsFinite(value) || value < 0 || value > 1)
                throw new InvalidDataException("Оценка " + input.Id + " вне диапазона [0,1].");
            values.Add(input.Id, value);
        }

        foreach (GraphNode node in order)
        {
            double score;
            if (node.Operation == "single")
            {
                GraphLink link = node.Links[0];
                score = Single(values[link.From], link.Coefficient);
            }
            else if (node.Operation == "and")
            {
                double[] conditions = node.Links.Select(link => values[link.From]).ToArray();
                score = And(node.GroupCoefficient, conditions);
            }
            else
            {
                double[] influences = node.Links.Select(link => link.Coefficient * values[link.From]).ToArray();
                score = Or(influences);
            }
            values.Add(node.Id, Math.Clamp(score, 0, 1));
        }

        List<OutputScore> outputs = graph.Nodes
            .Where(node => node.Category == "output")
            .Select(node => new OutputScore(node.Id, node.Title, values[node.Id]))
            .OrderByDescending(score => score.Value)
            .ThenBy(score => score.Id, StringComparer.Ordinal)
            .ToList();

        double maximum = outputs[0].Value;
        List<OutputScore> leaders = maximum <= 1e-12
            ? new List<OutputScore>()
            : outputs.Where(score => Math.Abs(score.Value - maximum) <= 1e-9).ToList();

        return new CalculationResult(scenario, values, outputs, leaders);
    }
}
