using System.Drawing;
using System.Drawing.Imaging;
using OpenCvSharp;

namespace Lab4Video;

public static class FastBitmap
{
    public static Bitmap FromBgr(Mat image)
    {
        if (image.Empty() || image.Type() != MatType.CV_8UC3)
            throw new ArgumentException("Для отображения требуется цветное изображение BGR.");

        var bitmap = new Bitmap(image.Cols, image.Rows, PixelFormat.Format24bppRgb);
        BitmapData? data = null;
        bool ok = false;
        try
        {
            data = bitmap.LockBits(new Rectangle(0, 0, bitmap.Width, bitmap.Height), ImageLockMode.WriteOnly, PixelFormat.Format24bppRgb);
            unsafe
            {
                int count = image.Cols * 3;
                for (int y = 0; y < image.Rows; y++)
                {
                    byte* source = (byte*)image.Ptr(y);
                    byte* target = (byte*)data.Scan0 + y * data.Stride;
                    Buffer.MemoryCopy(source, target, Math.Abs(data.Stride), count);
                }
            }
            ok = true;
            return bitmap;
        }
        finally
        {
            if (data is not null) bitmap.UnlockBits(data);
            if (!ok) bitmap.Dispose();
        }
    }
}
