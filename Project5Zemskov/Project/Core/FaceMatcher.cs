namespace Project5Zemskov.Core;

internal sealed record FaceMatch(string Label, string? ClosestProfile, double? Similarity, bool Recognized);

internal static class FaceMatcher
{
    public const double MatchThreshold = 0.363;
    public const double MinMargin = 0.04;

    public static FaceMatch Match(float[] query, IReadOnlyList<FaceProfile> profiles)
    {
        if (profiles.Count == 0)
            return new FaceMatch("База пуста", null, null, false);

        FaceProfile? bestProfile = null;
        double best = double.NegativeInfinity;
        double second = double.NegativeInfinity;
        foreach (var profile in profiles)
        {
            double score = profile.Embeddings.Max(sample => Cosine(query, sample));
            if (score > best)
            {
                second = best;
                best = score;
                bestProfile = profile;
            }
            else
            {
                second = Math.Max(second, score);
            }
        }

        string closestProfile = bestProfile!.Name;
        if (best < MatchThreshold)
            return new FaceMatch("Неизвестное лицо", closestProfile, best, false);
        if (best - second < MinMargin)
            return new FaceMatch("Неоднозначное совпадение", closestProfile, best, false);

        return new FaceMatch(closestProfile, closestProfile, best, true);
    }

    private static double Cosine(float[] first, float[] second)
    {
        double dot = 0;
        double firstNorm = 0;
        double secondNorm = 0;
        for (int i = 0; i < first.Length; i++)
        {
            double a = first[i];
            double b = second[i];
            dot += a * b;
            firstNorm += a * a;
            secondNorm += b * b;
        }

        return Math.Clamp(dot / Math.Sqrt(firstNorm * secondNorm), -1, 1);
    }
}
