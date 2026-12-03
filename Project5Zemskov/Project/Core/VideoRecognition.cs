using System.Diagnostics;
using OpenCvSharp;

namespace Project5Zemskov.Core;

internal sealed record RecognizedFace(FaceSample Face, FaceMatch Match);

internal sealed class VideoPause
{
    private TaskCompletionSource? release;

    public bool IsPaused => Volatile.Read(ref release) is not null;

    public void Pause() => Interlocked.CompareExchange(
        ref release, new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously), null);

    public void Resume() => Interlocked.Exchange(ref release, null)?.TrySetResult();

    public async Task WaitAsync(CancellationToken cancellation)
    {
        while (Volatile.Read(ref release) is { } paused)
            await paused.Task.WaitAsync(cancellation).ConfigureAwait(false);
    }
}

internal static class VideoRecognition
{
    public static async Task Run(
        VideoCapture capture,
        VideoPause pause,
        FaceProcessor processor,
        IReadOnlyList<FaceProfile> profiles,
        Func<Mat, IReadOnlyList<RecognizedFace>, long, Task> showFrame,
        CancellationToken cancellation)
    {
        double fps = capture.Fps;
        double frameInterval = 1d / (fps is >= 1 and <= 240 ? fps : 25);
        using var frame = new Mat();
        long number = 0;

        while (!cancellation.IsCancellationRequested)
        {
            await pause.WaitAsync(cancellation).ConfigureAwait(false);
            cancellation.ThrowIfCancellationRequested();
            long startedAt = Stopwatch.GetTimestamp();
            if (!capture.Read(frame) || frame.Empty())
            {
                if (number == 0)
                    throw new IOException("Не удалось прочитать кадр из выбранного источника.");
                break;
            }

            var results = Recognize(frame, processor, profiles);
            cancellation.ThrowIfCancellationRequested();
            await showFrame(frame, results, ++number).ConfigureAwait(false);
            double remaining = frameInterval - Stopwatch.GetElapsedTime(startedAt).TotalSeconds;
            if (remaining > 0)
                await Task.Delay(TimeSpan.FromSeconds(remaining), cancellation).ConfigureAwait(false);
        }
    }

    public static RecognizedFace[] Recognize(Mat frame, FaceProcessor processor, IReadOnlyList<FaceProfile> profiles) =>
        processor.Analyze(frame)
            .Select(face => new RecognizedFace(face, FaceMatcher.Match(face.Embedding, profiles)))
            .ToArray();
}
