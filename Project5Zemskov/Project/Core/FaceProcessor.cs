using OpenCvSharp;
using OpenCvSharp.Dnn;
using Size = OpenCvSharp.Size;

namespace Project5Zemskov.Core;

internal sealed record FaceSample(Rect Bounds, float[] Embedding, Point2f[] Landmarks, float DetectionScore);

internal sealed class FaceProcessor : IDisposable
{
    public const int EmbeddingLength = 128;
    private const int MaxSide = 960;
    private const int MinFaceSide = 40;
    private const long MaxImageBytes = 25 * 1024 * 1024;
    private readonly string detectorPath;
    private FaceDetectorYN? detector;
    private Size detectorSize;
    private readonly Net recognizer;
    private static readonly Point2f[] LandmarkTemplate =
    [
        new(38.2946f, 51.6963f), new(73.5318f, 51.5014f), new(56.0252f, 71.7366f),
        new(41.5493f, 92.3655f), new(70.7299f, 92.2041f)
    ];

    public FaceProcessor(string modelDirectory)
    {
        detectorPath = Path.Combine(modelDirectory, "face_detection_yunet_2023mar.onnx");
        if (!File.Exists(detectorPath))
            throw new FileNotFoundException("Не найден файл модели YuNet.", detectorPath);
        recognizer = CvDnn.ReadNetFromOnnx(
            File.ReadAllBytes(Path.Combine(modelDirectory, "face_recognition_sface_2021dec.onnx")))
            ?? throw new InvalidDataException("Не удалось загрузить модель SFace.");
    }

    public static Mat LoadPhoto(string path)
    {
        long length = new FileInfo(path).Length;
        if (length is 0 or > MaxImageBytes)
            throw new InvalidDataException("Размер файла фотографии должен быть от 1 байта до 25 МБ.");

        Mat image = Cv2.ImDecode(File.ReadAllBytes(path), ImreadModes.Color);
        if (!image.Empty() && image.Width >= MinFaceSide && image.Height >= MinFaceSide)
            return image;

        image.Dispose();
        throw new InvalidDataException("Не удалось прочитать фотографию или её размер меньше 40 × 40 пикселей.");
    }

    public FaceSample RequireSingleFace(Mat image)
    {
        var faces = Analyze(image);
        return faces.Count switch
        {
            1 => faces[0],
            0 => throw new InvalidDataException("Лицо не обнаружено. Выберите чёткую фотографию крупным планом."),
            _ => throw new InvalidDataException("На фотографии найдено несколько лиц. Выберите снимок с одним лицом.")
        };
    }

    public IReadOnlyList<FaceSample> Analyze(Mat image)
    {
        using var reduced = new Mat();
        double scale = Math.Min(1d, (double)MaxSide / Math.Max(image.Width, image.Height));
        Mat input = image;
        if (scale < 1)
        {
            var size = new Size(Math.Max(1, (int)Math.Round(image.Width * scale)),
                Math.Max(1, (int)Math.Round(image.Height * scale)));
            Cv2.Resize(image, reduced, size, interpolation: InterpolationFlags.Area);
            input = reduced;
        }

        Size inputSize = input.Size();
        if (detector is null || detectorSize != inputSize)
        {
            var next = FaceDetectorYN.Create(detectorPath, string.Empty, inputSize, 0.85f, 0.3f, 500);
            detector?.Dispose();
            detector = next;
            detectorSize = inputSize;
        }

        using var detections = new Mat();
        detector.Detect(input, detections);
        if (detections.Empty())
            return [];
        using var aligned = new Mat();
        var results = new List<FaceSample>();
        float scaleX = (float)image.Width / input.Width;
        float scaleY = (float)image.Height / input.Height;

        var rows = detections.AsRows<float>();
        int count = detections.Rows;
        for (int row = 0; row < count; row++)
        {
            var detection = rows[row];
            float width = detection[2];
            float height = detection[3];
            if (width < MinFaceSide || height < MinFaceSide)
                continue;

            float x = detection[0];
            float y = detection[1];
            int left = Math.Clamp((int)Math.Floor(x * scaleX), 0, image.Width);
            int top = Math.Clamp((int)Math.Floor(y * scaleY), 0, image.Height);
            int right = Math.Clamp((int)Math.Ceiling((x + width) * scaleX), 0, image.Width);
            int bottom = Math.Clamp((int)Math.Ceiling((y + height) * scaleY), 0, image.Height);
            if (right <= left || bottom <= top)
                continue;

            var landmarks = new Point2f[5];
            for (int i = 0; i < landmarks.Length; i++)
            {
                landmarks[i] = new Point2f(
                    detection[4 + 2 * i],
                    detection[5 + 2 * i]);
            }

            Align(input, landmarks, aligned);
            using var blob = CvDnn.BlobFromImage(aligned, 1, new Size(112, 112), Scalar.All(0), swapRB: true);
            recognizer.SetInput(blob);
            using var feature = recognizer.Forward();
            if (!feature.GetArray(out float[] embedding) || !ProfileDatabase.IsEmbeddingValid(embedding))
                throw new InvalidDataException("Модель вернула некорректный вектор признаков.");

            double norm = Math.Sqrt(embedding.Sum(value => (double)value * value));
            for (int i = 0; i < embedding.Length; i++)
                embedding[i] = (float)(embedding[i] / norm);

            var mappedLandmarks = landmarks.Select(point => new Point2f(point.X * scaleX, point.Y * scaleY)).ToArray();
            results.Add(new FaceSample(new Rect(left, top, right - left, bottom - top), embedding,
                mappedLandmarks, detection[14]));
        }

        return results;
    }

    private static void Align(Mat input, Point2f[] landmarks, Mat aligned)
    {
        double sourceX = landmarks.Average(point => (double)point.X);
        double sourceY = landmarks.Average(point => (double)point.Y);
        double targetX = LandmarkTemplate.Average(point => (double)point.X);
        double targetY = LandmarkTemplate.Average(point => (double)point.Y);
        double dot = 0;
        double cross = 0;
        double squared = 0;
        for (int i = 0; i < landmarks.Length; i++)
        {
            double x = landmarks[i].X - sourceX;
            double y = landmarks[i].Y - sourceY;
            double u = LandmarkTemplate[i].X - targetX;
            double v = LandmarkTemplate[i].Y - targetY;
            dot += x * u + y * v;
            cross += x * v - y * u;
            squared += x * x + y * y;
        }

        if (squared <= 0)
            throw new InvalidDataException("Не удалось выровнять лицо по опорным точкам.");

        double a = dot / squared;
        double b = cross / squared;
        using var transform = Mat.FromArray(new double[,]
        {
            { a, -b, targetX - a * sourceX + b * sourceY },
            { b, a, targetY - b * sourceX - a * sourceY }
        });
        Cv2.WarpAffine(input, aligned, transform, new Size(112, 112));
    }

    public void Dispose()
    {
        recognizer.Dispose();
        detector?.Dispose();
    }
}
