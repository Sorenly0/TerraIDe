using System.Diagnostics;
using OpenCvSharp;

namespace Project5Zemskov.Core;

internal sealed record RecognizedFace(FaceSample Face, FaceMatch Match);

internal readonly record struct VideoPosition(long Index, long FrameCount, double FramesPerSecond);

internal static class VideoRecognition
{
    public const double DefaultFramesPerSecond = 25;

    public static async Task Run(
        VideoCapture capture,
        long startFrame,
        bool play,
        FaceProcessor processor,
        IReadOnlyList<FaceProfile> profiles,
        Func<Mat, IReadOnlyList<RecognizedFace>, VideoPosition, Task> showFrame,
        CancellationToken cancellation)
    {
        cancellation.ThrowIfCancellationRequested();
        double reportedRate = capture.Fps;
        double fps = reportedRate is >= 1 and <= 240 ? reportedRate : DefaultFramesPerSecond;
        double frameInterval = 1d / fps;
        double reportedCount = capture.Get(VideoCaptureProperties.FrameCount);
        long frameCount = reportedCount is >= 1 and < long.MaxValue ? (long)reportedCount : 0;
        long index = frameCount > 0 ? Math.Min(startFrame, frameCount - 1) : startFrame;
        if (index > 0 && !capture.Set(VideoCaptureProperties.PosFrames, index))
            throw new IOException("Не удалось перейти к выбранному кадру.");

        long firstFrame = index;
        using var frame = new Mat();
        while (!cancellation.IsCancellationRequested)
        {
            long startedAt = Stopwatch.GetTimestamp();
            if (!capture.Read(frame) || frame.Empty())
            {
                if (index == firstFrame)
                    throw new IOException("Не удалось прочитать выбранный кадр видео.");
                break;
            }

            var results = Recognize(frame, processor, profiles);
            cancellation.ThrowIfCancellationRequested();
            await showFrame(frame, results, new VideoPosition(index, frameCount, fps)).ConfigureAwait(false);
            if (!play)
                return;

            index++;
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
