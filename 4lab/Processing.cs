using OpenCvSharp;

namespace Lab4Video;

public readonly record struct PhotoMatch(int First, int Second, int Count);

public static class Processing
{
    public static List<PhotoMatch> ComparePhotos(IReadOnlyList<Mat> images)
    {
        if (images.Count is < 4 or > 9)
            throw new ArgumentException("Необходимо выбрать от 4 до 9 фотографий.");

        using var orb = ORB.Create(1500);
        using var matcher = new BFMatcher(NormTypes.Hamming, false);
        var descriptors = new List<Mat>();
        try
        {
            foreach (Mat image in images)
            {
                using var gray = new Mat();
                Cv2.CvtColor(image, gray, ColorConversionCodes.BGR2GRAY);
                using var small = new Mat();
                double scale = Math.Min(1.0, 900.0 / Math.Max(gray.Cols, gray.Rows));
                if (scale < 1)
                    Cv2.Resize(gray, small, new OpenCvSharp.Size(), scale, scale, InterpolationFlags.Area);
                else
                    gray.CopyTo(small);
                var descriptor = new Mat();
                orb.DetectAndCompute(small, null, out _, descriptor);
                descriptors.Add(descriptor);
            }

            var results = new List<PhotoMatch>();
            for (int a = 0; a < images.Count; a++)
            {
                for (int b = a + 1; b < images.Count; b++)
                {
                    int count = 0;
                    if (!descriptors[a].Empty() && !descriptors[b].Empty())
                    {
                        var matches = matcher.KnnMatch(descriptors[a], descriptors[b], 2);
                        foreach (var neighbours in matches)
                            if (neighbours.Length >= 2 && neighbours[0].Distance < 0.75f * neighbours[1].Distance)
                                count++;
                    }
                    results.Add(new PhotoMatch(a, b, count));
                }
            }
            return results.OrderByDescending(x => x.Count).ThenBy(x => x.First).ThenBy(x => x.Second).ToList();
        }
        finally
        {
            foreach (var descriptor in descriptors) descriptor.Dispose();
        }
    }

    public static void CleanForeground(Mat mask)
    {
        Cv2.Threshold(mask, mask, 200, 255, ThresholdTypes.Binary);
        using var element = Cv2.GetStructuringElement(MorphShapes.Ellipse, new OpenCvSharp.Size(5, 5));
        Cv2.MorphologyEx(mask, mask, MorphTypes.Open, element);
    }

    public static Mat MaskView(Mat foreground)
    {
        var output = new Mat();
        Cv2.CvtColor(foreground, output, ColorConversionCodes.GRAY2BGR);
        return output;
    }

    public static Mat ReplaceBackground(Mat frame, Mat mask, Mat preparedBackground)
    {
        var output = preparedBackground.Clone();
        frame.CopyTo(output, mask);
        return output;
    }

    public static Mat BlurMotion(Mat frame, Mat mask, int strength)
    {
        int kernel = Math.Clamp(strength, 1, 20) * 2 + 1;
        using var blurred = new Mat();
        Cv2.GaussianBlur(frame, blurred, new OpenCvSharp.Size(kernel, kernel), 0);
        var output = frame.Clone();
        blurred.CopyTo(output, mask);
        return output;
    }

    /// <summary>
    /// Визуализация плотного оптического потока. Данные между соседними кадрами
    /// сглаживаются во времени, поэтому стрелки не вспыхивают на каждом кадре.
    /// При остановке движения векторы постепенно затухают.
    /// </summary>
    public sealed class FlowTracker : IDisposable
    {
        private Mat? previousGray;
        private Mat? smoothedFlow;
        private const double PreviousWeight = 0.72;
        private const float MinimalMotion = 0.30f;

        public void Reset()
        {
            previousGray?.Dispose();
            previousGray = null;
            smoothedFlow?.Dispose();
            smoothedFlow = null;
        }

        public Mat Render(Mat frame)
        {
            using var gray = new Mat();
            Cv2.CvtColor(frame, gray, ColorConversionCodes.BGR2GRAY);
            Mat result = frame.Clone();

            if (previousGray is null || previousGray.Cols != gray.Cols || previousGray.Rows != gray.Rows)
            {
                Reset();
                previousGray = gray.Clone();
                return result;
            }

            using (var currentFlow = new Mat())
            {
                // Точные векторы с пирамидой из трёх уровней; метод работает
                // в автоматически уменьшенном разрешении для 4K-видео.
                Cv2.CalcOpticalFlowFarneback(
                    previousGray, gray, currentFlow,
                    0.5, 3, 15, 3, 5, 1.1, OpticalFlowFlags.None);

                if (smoothedFlow is null || smoothedFlow.Cols != currentFlow.Cols || smoothedFlow.Rows != currentFlow.Rows)
                {
                    smoothedFlow?.Dispose();
                    smoothedFlow = currentFlow.Clone();
                }
                else
                {
                    // Экспоненциальное усреднение направления и скорости
                    // подавляет одиночные резкие отклики, не оставляя
                    // «замороженные» стрелки после остановки движения.
                    Cv2.AddWeighted(smoothedFlow, PreviousWeight, currentFlow,
                        1.0 - PreviousWeight, 0, smoothedFlow);
                }
            }

            int height = frame.Rows;
            int width = frame.Cols;
            int step = Math.Max(18, Math.Min(width, height) / 20);
            for (int y = step / 2; y < height; y += step)
            {
                for (int x = step / 2; x < width; x += step)
                {
                    Point2f vector = smoothedFlow.At<Point2f>(y, x);
                    float speed = MathF.Sqrt(vector.X * vector.X + vector.Y * vector.Y);
                    if (!float.IsFinite(speed) || speed < MinimalMotion) continue;

                    // Ограничение длины защищает от редких выбросов Farneback.
                    float length = Math.Clamp(speed * 3.0f, 2.0f, 20.0f);
                    float dx = vector.X / speed * length;
                    float dy = vector.Y / speed * length;
                    var from = new OpenCvSharp.Point(x, y);
                    var to = new OpenCvSharp.Point(
                        x + (int)MathF.Round(dx), y + (int)MathF.Round(dy));
                    Cv2.ArrowedLine(result, from, to, new Scalar(40, 235, 70),
                        2, LineTypes.AntiAlias, 0, 0.25);
                }
            }

            gray.CopyTo(previousGray);
            return result;
        }

        public void Dispose() => Reset();
    }
}
