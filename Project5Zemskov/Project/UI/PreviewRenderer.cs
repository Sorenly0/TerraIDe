using System.Drawing.Drawing2D;
using System.Drawing.Imaging;
using OpenCvSharp;

namespace Project5Zemskov.UI;

internal sealed record PreviewFace(Rect Bounds, string Label, bool Recognized, Point2f[]? Landmarks = null);

internal static class PreviewRenderer
{
    public static Bitmap Render(Mat frame, IReadOnlyList<PreviewFace> faces)
    {
        const int maxSide = 1400;
        double scale = Math.Min(1d, (double)maxSide / Math.Max(frame.Width, frame.Height));
        int width = Math.Max(1, (int)Math.Round(frame.Width * scale));
        int height = Math.Max(1, (int)Math.Round(frame.Height * scale));
        var bitmap = new Bitmap(width, height, PixelFormat.Format24bppRgb);

        try
        {
            var bits = bitmap.LockBits(new Rectangle(0, 0, width, height), ImageLockMode.WriteOnly, bitmap.PixelFormat);
            try
            {
                using var pixels = Mat.FromPixelData(height, width, MatType.CV_8UC3, bits.Scan0, bits.Stride);
                if (scale == 1)
                    frame.CopyTo(pixels);
                else
                    Cv2.Resize(frame, pixels, new OpenCvSharp.Size(width, height), interpolation: InterpolationFlags.Area);
            }
            finally
            {
                bitmap.UnlockBits(bits);
            }

            using var graphics = Graphics.FromImage(bitmap);
            graphics.SmoothingMode = SmoothingMode.AntiAlias;
            int longSide = Math.Max(width, height);
            float stroke = Math.Clamp(longSide / 300f, 2f, 4.5f);
            using var font = new Font("Segoe UI", Math.Clamp(longSide / 36f, 15f, 38f), FontStyle.Bold, GraphicsUnit.Pixel);
            using var format = new StringFormat { Trimming = StringTrimming.EllipsisCharacter, FormatFlags = StringFormatFlags.NoWrap };
            float scaleX = (float)width / frame.Width;
            float scaleY = (float)height / frame.Height;

            foreach (var face in faces)
            {
                var bounds = new RectangleF(face.Bounds.X * scaleX, face.Bounds.Y * scaleY,
                    face.Bounds.Width * scaleX, face.Bounds.Height * scaleY);
                var color = face.Recognized ? Color.FromArgb(72, 210, 140) : Color.FromArgb(255, 179, 70);
                using var pen = new Pen(color, stroke);
                using var points = new SolidBrush(color);
                graphics.DrawRectangle(pen, bounds.X, bounds.Y, bounds.Width, bounds.Height);
                if (face.Landmarks is not null)
                {
                    foreach (var point in face.Landmarks)
                        graphics.FillEllipse(points, point.X * scaleX - stroke, point.Y * scaleY - stroke, 2 * stroke, 2 * stroke);
                }

                float labelWidth = Math.Min(width, graphics.MeasureString(face.Label, font).Width + 13);
                float labelHeight = font.GetHeight(graphics) + 6;
                float labelX = Math.Clamp(bounds.X, 0, width - labelWidth);
                float labelY = Math.Max(0, bounds.Y - labelHeight);
                graphics.FillRectangle(Brushes.Black, labelX, labelY, labelWidth, labelHeight);
                graphics.DrawString(face.Label, font, Brushes.White,
                    new RectangleF(labelX + 5, labelY + 3, labelWidth - 5, labelHeight - 3), format);
            }

            return bitmap;
        }
        catch
        {
            bitmap.Dispose();
            throw;
        }
    }
}
