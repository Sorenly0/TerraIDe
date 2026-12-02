using System.Text.Json;

namespace DbmsExpertSystem.WeightedGraph;

public static class GraphRepository
{
    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        PropertyNameCaseInsensitive = true
    };

    public static GraphDefinition LoadGraph(string path)
    {
        string json = File.ReadAllText(path);
        return JsonSerializer.Deserialize<GraphDefinition>(json, JsonOptions)
            ?? throw new InvalidDataException("Файл графа пуст.");
    }

    public static ScenarioSet LoadScenarios(string path)
    {
        string json = File.ReadAllText(path);
        ScenarioSet data = JsonSerializer.Deserialize<ScenarioSet>(json, JsonOptions)
            ?? throw new InvalidDataException("Файл сценариев пуст.");

        if (data.Scenarios.Count < 3)
            throw new InvalidDataException("Необходимо не менее трёх сценариев.");

        HashSet<string> identifiers = new(StringComparer.Ordinal);
        foreach (GraphScenario scenario in data.Scenarios)
        {
            if (string.IsNullOrWhiteSpace(scenario.Id) || !identifiers.Add(scenario.Id))
                throw new InvalidDataException("Пустой или повторяющийся ID сценария.");
        }
        return data;
    }

    public static List<GraphNode> ValidateGraph(GraphDefinition graph)
    {
        if (graph.Inputs.Count < 10)
            throw new InvalidDataException("В графе должно быть не менее 10 входов.");

        if (graph.Nodes.Count(node => node.Category == "output") < 10)
            throw new InvalidDataException("В графе должно быть не менее 10 выходов.");

        HashSet<string> allIds = new(StringComparer.Ordinal);
        foreach (GraphInput input in graph.Inputs)
        {
            if (string.IsNullOrWhiteSpace(input.Id) || !allIds.Add(input.Id))
                throw new InvalidDataException("Неверный ID входного узла: " + input.Id);
        }

        Dictionary<string, GraphNode> byId = new(StringComparer.Ordinal);
        foreach (GraphNode node in graph.Nodes)
        {
            if (string.IsNullOrWhiteSpace(node.Id) || !allIds.Add(node.Id))
                throw new InvalidDataException("Повтор или пустой ID узла: " + node.Id);

            if (node.Category != "output" && node.Category != "intermediate")
                throw new InvalidDataException("Неизвестная категория узла: " + node.Id);

            if (node.Operation != "and" && node.Operation != "or" && node.Operation != "single")
                throw new InvalidDataException("Неизвестная операция в узле: " + node.Id);

            if (node.Operation == "single" && node.Links.Count != 1 ||
                node.Operation == "and" && node.Links.Count < 2 ||
                node.Operation == "or" && node.Links.Count < 2)
                throw new InvalidDataException("Неверное число связей в узле: " + node.Id);

            CheckCoefficient(node.GroupCoefficient, node.Id);
            if (node.Operation != "and" && Math.Abs(node.GroupCoefficient - 1) > 1e-12)
                throw new InvalidDataException("Коэффициент группы используется только для И: " + node.Id);

            HashSet<string> sources = new(StringComparer.Ordinal);
            foreach (GraphLink link in node.Links)
            {
                if (string.IsNullOrWhiteSpace(link.From) || !sources.Add(link.From))
                    throw new InvalidDataException("Повтор или пустой источник связи: " + node.Id);
                CheckCoefficient(link.Coefficient, node.Id + " <- " + link.From);
                if (node.Operation == "and" && Math.Abs(link.Coefficient - 1) > 1e-12)
                    throw new InvalidDataException("У дуг группы И коэффициент должен быть равен 1: " + node.Id);
            }
            byId.Add(node.Id, node);
        }

        Dictionary<string, int> indegree = new(StringComparer.Ordinal);
        Dictionary<string, List<string>> forward = new(StringComparer.Ordinal);
        foreach (GraphNode node in graph.Nodes)
        {
            indegree[node.Id] = 0;
            forward[node.Id] = new List<string>();
        }

        foreach (GraphNode node in graph.Nodes)
        {
            foreach (GraphLink link in node.Links)
            {
                if (!allIds.Contains(link.From))
                    throw new InvalidDataException("Неизвестный узел " + link.From + " в связи с " + node.Id);
                if (byId.ContainsKey(link.From))
                {
                    indegree[node.Id]++;
                    forward[link.From].Add(node.Id);
                }
            }
        }

        SortedSet<string> ready = new(StringComparer.Ordinal);
        foreach (KeyValuePair<string, int> pair in indegree)
        {
            if (pair.Value == 0)
                ready.Add(pair.Key);
        }

        List<GraphNode> sorted = new();
        while (ready.Count > 0)
        {
            string current = ready.Min!;
            ready.Remove(current);
            sorted.Add(byId[current]);

            foreach (string target in forward[current])
            {
                indegree[target]--;
                if (indegree[target] == 0)
                    ready.Add(target);
            }
        }

        if (sorted.Count != graph.Nodes.Count)
            throw new InvalidDataException("В графе обнаружен цикл. Расчёт невозможен.");

        return sorted;
    }

    private static void CheckCoefficient(double coefficient, string location)
    {
        if (!double.IsFinite(coefficient) || coefficient < 0 || coefficient > 1)
            throw new InvalidDataException("Коэффициент вне диапазона [0,1]: " + location);
    }
}
