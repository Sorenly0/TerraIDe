using System.Text.Json;

namespace Project5Zemskov.Core;

internal sealed record FaceProfile(Guid Id, string Name, float[][] Embeddings);

internal sealed class ProfileDatabase
{
    private const string Model = "sface-2021dec";
    private static readonly JsonSerializerOptions JsonOptions = new() { WriteIndented = true };
    private readonly string path;
    private FaceProfile[] profiles;

    private sealed record Payload(int Version, string Model, FaceProfile[] Profiles);

    public ProfileDatabase(string path)
    {
        this.path = path;
        try
        {
            using var stream = File.OpenRead(path);
            var contents = JsonSerializer.Deserialize<Payload>(stream, JsonOptions);
            if (contents is not { Version: 1, Model: Model, Profiles: not null } ||
                contents.Profiles.Any(profile => profile is null || profile.Id == Guid.Empty ||
                    !IsNameValid(profile.Name) || profile.Embeddings is not { Length: > 0 } ||
                    profile.Embeddings.Any(embedding => !IsEmbeddingValid(embedding))) ||
                contents.Profiles.Select(profile => profile.Id).Distinct().Count() != contents.Profiles.Length ||
                contents.Profiles.Select(profile => profile.Name).Distinct(StringComparer.OrdinalIgnoreCase).Count() != contents.Profiles.Length)
            {
                throw new InvalidDataException("Содержимое базы лиц повреждено или относится к другой версии модели.");
            }

            profiles = contents.Profiles;
        }
        catch (FileNotFoundException)
        {
            profiles = [];
        }
        catch (DirectoryNotFoundException)
        {
            profiles = [];
        }
        catch (JsonException ex)
        {
            throw new InvalidDataException("Файл базы лиц повреждён: " + path, ex);
        }
    }

    public IReadOnlyList<FaceProfile> Profiles => profiles;

    private static bool IsNameValid(string? name) =>
        name is { Length: >= 1 and <= 60 } && name == name.Trim() && !name.Any(char.IsControl);

    public static bool IsEmbeddingValid(float[]? embedding) =>
        embedding is { Length: FaceProcessor.EmbeddingLength } &&
        embedding.All(float.IsFinite) &&
        embedding.Any(value => value != 0);

    public FaceProfile CreateProfile(IReadOnlyCollection<float[]> embeddings)
    {
        ValidateEmbeddings(embeddings);
        var labels = profiles.Select(profile => profile.Name).ToHashSet(StringComparer.OrdinalIgnoreCase);
        int number = 1;
        while (labels.Contains($"Профиль {number}"))
            number++;

        var profile = new FaceProfile(Guid.NewGuid(), $"Профиль {number}", embeddings.ToArray());
        Save([.. profiles, profile]);
        return profile;
    }

    public FaceProfile AddSamples(Guid id, IReadOnlyCollection<float[]> embeddings)
    {
        ValidateEmbeddings(embeddings);
        var existing = profiles.FirstOrDefault(profile => profile.Id == id)
            ?? throw new InvalidDataException("Выбранный профиль отсутствует в базе.");
        var updated = existing with { Embeddings = [.. existing.Embeddings, .. embeddings] };
        Save(profiles.Select(profile => profile.Id == id ? updated : profile).ToArray());
        return updated;
    }

    private static void ValidateEmbeddings(IReadOnlyCollection<float[]> embeddings)
    {
        if (embeddings.Count == 0 || embeddings.Any(embedding => !IsEmbeddingValid(embedding)))
            throw new InvalidDataException("Для профиля требуется хотя бы один корректный вектор признаков.");
    }

    public void Delete(Guid id) => Save(profiles.Where(profile => profile.Id != id).ToArray());

    private void Save(FaceProfile[] next)
    {
        string directory = Path.GetDirectoryName(path)!;
        Directory.CreateDirectory(directory);
        string temporaryPath = Path.Combine(directory, Path.GetRandomFileName());
        try
        {
            using (var stream = new FileStream(temporaryPath, FileMode.CreateNew, FileAccess.Write))
            {
                JsonSerializer.Serialize(stream, new Payload(1, Model, next), JsonOptions);
                stream.Flush(true);
            }

            File.Move(temporaryPath, path, overwrite: true);
            profiles = next;
        }
        finally
        {
            File.Delete(temporaryPath);
        }
    }
}
