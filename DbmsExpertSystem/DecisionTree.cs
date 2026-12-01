using System.Text.Json;

namespace DbmsExpertSystem;

public sealed record Choice(string Id, string Label, string Next);
public sealed record Question(string Prompt, Choice[] Choices);
public sealed record Product(string Name, string Architecture, string License, string Capabilities, string Caveat);
public sealed record Outcome(string? ProductId, string Title, string Reason, string Check, int[] Sources);
public sealed record Scenario(string Id, string Title, string[] Answers, string ExpectedOutcome);
public sealed record Step(string QuestionId, string Prompt, string ChoiceId, string Label);
public sealed record Result(string Id, Outcome Outcome, Product? Product);
public sealed record Evaluation(Step[] Path, string? QuestionId, Question? Question, Result? Result);
public sealed record EvaluationRequest(string[]? Answers);

public sealed class DecisionTree
{
    public required string Root { get; init; }
    public required Dictionary<string, Question> Questions { get; init; }
    public required Dictionary<string, Product> Products { get; init; }
    public required Dictionary<string, Outcome> Outcomes { get; init; }
    public required Scenario[] Scenarios { get; init; }

    public static DecisionTree Load(string path)
    {
        using var file = File.OpenRead(path);
        var tree = JsonSerializer.Deserialize<DecisionTree>(file, new JsonSerializerOptions(JsonSerializerDefaults.Web))
            ?? throw new InvalidDataException("Файл базы знаний пуст.");
        tree.Validate();
        return tree;
    }

    public Evaluation Evaluate(IReadOnlyList<string> answers)
    {
        var path = new List<Step>();
        string node = Root;
        foreach (string answer in answers)
        {
            if (!Questions.TryGetValue(node, out var question))
                throw new ArgumentException("Консультация уже завершена. Уберите лишние ответы.");

            var choice = question.Choices.FirstOrDefault(c => c.Id == answer)
                ?? throw new ArgumentException($"Выберите допустимый ответ на вопрос «{question.Prompt}».");
            path.Add(new Step(node, question.Prompt, choice.Id, choice.Label));
            node = choice.Next;
        }

        if (Questions.TryGetValue(node, out var next))
            return new Evaluation(path.ToArray(), node, next, null);

        var outcome = Outcomes[node];
        var product = outcome.ProductId is { } key ? Products[key] : null;
        return new Evaluation(path.ToArray(), null, null, new Result(node, outcome, product));
    }

    public void Validate()
    {
        if (!Questions.ContainsKey(Root) || Questions.Keys.Intersect(Outcomes.Keys).Any())
            throw new InvalidDataException("Не задан корень или идентификаторы вопросов и исходов пересекаются.");

        var visited = new HashSet<string>();
        Visit(Root, 0);
        if (visited.Count != Questions.Count + Outcomes.Count)
            throw new InvalidDataException("Дерево содержит недостижимые узлы.");

        if (Products.Count != 5 || Outcomes.Values.Count(outcome => outcome.ProductId is not null) < 20)
            throw new InvalidDataException("Ожидаются пять СУБД и минимум 20 профилей.");
        if (Scenarios.Select(s => s.Id).Distinct().Count() != Scenarios.Length)
            throw new InvalidDataException("Идентификаторы сценариев должны быть уникальны.");
        foreach (var scenario in Scenarios)
            if (Evaluate(scenario.Answers).Result?.Id != scenario.ExpectedOutcome)
                throw new InvalidDataException($"Контрольный сценарий {scenario.Id} не совпадает с базой знаний.");

        void Visit(string id, int depth)
        {
            if (!visited.Add(id))
                throw new InvalidDataException($"Узел {id} повторяется. Дерево должно иметь один путь к каждому узлу.");

            if (Questions.TryGetValue(id, out var question))
            {
                if (string.IsNullOrWhiteSpace(question.Prompt) || question.Choices.Length < 2 ||
                    question.Choices.Select(c => c.Id).Distinct().Count() != question.Choices.Length ||
                    question.Choices.Any(c => string.IsNullOrWhiteSpace(c.Id) || string.IsNullOrWhiteSpace(c.Label)))
                    throw new InvalidDataException($"Неверные варианты ответа в узле {id}.");

                foreach (var choice in question.Choices)
                    Visit(choice.Next, depth + 1);
                return;
            }

            if (!Outcomes.TryGetValue(id, out var outcome))
                throw new InvalidDataException($"Отсутствует узел {id}.");
            if (outcome.ProductId is { } product && (!Products.ContainsKey(product) || depth < 5))
                throw new InvalidDataException($"Неверный фрейм СУБД или глубина пути в узле {id}.");
            if (outcome.Sources.Length == 0 || outcome.Sources.Any(n => n < 1))
                throw new InvalidDataException($"Проверьте ссылки на источники для узла {id}.");
        }
    }
}
