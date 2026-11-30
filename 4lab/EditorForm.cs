using System.Diagnostics;
using System.Drawing;
using System.Windows.Forms;
using OpenCvSharp;

namespace Lab4Video;

public sealed class EditorForm : Form
{
    private enum VideoMode { Original, Mask, Replace, Blur, Flow }

    private readonly FlowLayoutPanel toolbar = new() { Dock = DockStyle.Fill, WrapContents = false, AutoScroll = true, Padding = new Padding(7, 6, 5, 0), BackColor = Color.FromArgb(236, 240, 246) };
    private readonly FlowLayoutPanel photoToolbar = new() { AutoSize = true, WrapContents = false, Margin = new Padding(0) };
    private readonly FlowLayoutPanel videoToolbar = new() { AutoSize = true, WrapContents = false, Margin = new Padding(0) };
    private readonly FlowLayoutPanel settings = new() { Dock = DockStyle.Fill, WrapContents = false, AutoScroll = true, Padding = new Padding(12, 7, 4, 0), BackColor = Color.FromArgb(248, 249, 252) };
    private readonly PictureBox first = new() { Dock = DockStyle.Fill, SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.FromArgb(29, 35, 43) };
    private readonly PictureBox second = new() { Dock = DockStyle.Fill, SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.FromArgb(29, 35, 43) };
    private readonly Label firstTitle = new() { Dock = DockStyle.Top, Height = 27, Text = "Фотография 1", TextAlign = ContentAlignment.MiddleCenter };
    private readonly Label secondTitle = new() { Dock = DockStyle.Top, Height = 27, Text = "Фотография 2", TextAlign = ContentAlignment.MiddleCenter };
    private readonly SplitContainer preview = new() { Dock = DockStyle.Fill, Orientation = Orientation.Vertical, SplitterWidth = 6 };
    private readonly ListView matchList = new() { Dock = DockStyle.Fill, View = View.Details, FullRowSelect = true, GridLines = true, MultiSelect = false, HideSelection = false };
    private readonly Label videoInfo = new() { Dock = DockStyle.Fill, Text = "Видео не выбрано", AutoEllipsis = true, TextAlign = ContentAlignment.MiddleLeft, Padding = new Padding(10, 0, 10, 0) };
    private readonly Label frameInfo = new()
    {
        Dock = DockStyle.Fill,
        AutoEllipsis = true,
        Text = "Кадр: — | Скорость: — кадр/с",
        TextAlign = ContentAlignment.MiddleLeft,
        Padding = new Padding(10, 0, 10, 0),
    };
    private readonly Label status = new() { Dock = DockStyle.Fill, AutoEllipsis = true, Text = "Откройте одно видео или выберите 4–9 фотографий", TextAlign = ContentAlignment.MiddleLeft, Padding = new Padding(12, 0, 8, 0), BackColor = Color.FromArgb(230, 236, 243) };
    private readonly TrackBar blurSlider = new() { Minimum = 1, Maximum = 20, Value = 6, SmallChange = 1, LargeChange = 1, TickStyle = TickStyle.None, Width = 205, Height = 32, AutoSize = false };
    private readonly Label blurLabel = new() { Text = "Уровень: 6 из 20", AutoSize = true, TextAlign = ContentAlignment.MiddleLeft, MinimumSize = new System.Drawing.Size(130, 0), Margin = new Padding(8, 9, 10, 0) };
    private readonly TableLayoutPanel main = new() { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 5 };
    private readonly TableLayoutPanel center = new() { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 2 };
    private readonly TableLayoutPanel videoPanel = new() { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 2, BackColor = Color.FromArgb(245, 248, 252) };
    private Button compareButton = null!;
    private Button pauseButton = null!;

    private readonly List<Mat> photos = new();
    private readonly List<string> photoNames = new();
    private int photoVersion;
    private CancellationTokenSource? playbackCancellation;
    private Task? playbackTask;
    private int playbackVersion;
    private int pendingUiFrame;
    private volatile bool paused;
    private volatile bool isVideo;
    private int selectedMode;
    private int blurStrength = 6;
    private string? videoFile;
    private string? replacementFile;
    private int replacementVersion;
    private double actualFps;
    private long lastStatsTick;
    private int displayedFramesInWindow;
    private bool playbackFinished;

    public EditorForm()
    {
        Text = "Редактор изображений и видео";
        MinimumSize = new System.Drawing.Size(1020, 620);
        ClientSize = new System.Drawing.Size(1420, 820);
        AutoScaleMode = AutoScaleMode.Dpi;
        StartPosition = FormStartPosition.CenterScreen;
        Font = new Font("Segoe UI", 10);

        toolbar.Controls.Add(CreateButton("Открыть файл", 155, OpenFile));
        compareButton = CreateButton("Найти похожие", 160, ComparePhotos);
        photoToolbar.Controls.Add(compareButton);
        toolbar.Controls.Add(photoToolbar);
        pauseButton = CreateButton("Пауза", 90, TogglePause);
        videoToolbar.Controls.Add(pauseButton);
        videoToolbar.Controls.Add(CreateButton("Сначала", 88, RestartVideo));
        videoToolbar.Controls.Add(CreateButton("Оригинал", 100, () => SetMode(VideoMode.Original)));
        videoToolbar.Controls.Add(CreateButton("Вычитание фона", 160, () => SetMode(VideoMode.Mask)));
        videoToolbar.Controls.Add(CreateButton("Заменить фон", 145, PickBackground));
        videoToolbar.Controls.Add(CreateButton("Размытие", 110, () => SetMode(VideoMode.Blur)));
        videoToolbar.Controls.Add(CreateButton("Оптический поток", 170, () => SetMode(VideoMode.Flow)));
        toolbar.Controls.Add(videoToolbar);

        settings.Controls.Add(CreateLabel("Сила размытия движущихся объектов:"));
        settings.Controls.Add(CreateLabel("1"));
        settings.Controls.Add(blurSlider);
        settings.Controls.Add(CreateLabel("20"));
        settings.Controls.Add(blurLabel);
        blurSlider.ValueChanged += (_, _) =>
        {
            int level = blurSlider.Value;
            Volatile.Write(ref blurStrength, level);
            blurLabel.Text = $"Уровень: {level} из 20";
        };

        preview.Panel1.Controls.Add(first);
        preview.Panel1.Controls.Add(firstTitle);
        preview.Panel2.Controls.Add(second);
        preview.Panel2.Controls.Add(secondTitle);
        center.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        center.RowStyles.Add(new RowStyle(SizeType.Absolute, 112));
        matchList.Columns.Add("Пара фотографий", 300);
        matchList.Columns.Add("Совпадения ORB", 165);
        matchList.Columns.Add("Файлы", 660);
        matchList.DoubleClick += (_, _) => ShowSelectedPair();
        center.Controls.Add(preview, 0, 0);
        center.Controls.Add(matchList, 0, 1);

        videoPanel.RowStyles.Add(new RowStyle(SizeType.Absolute, 31));
        videoPanel.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        videoPanel.Controls.Add(videoInfo, 0, 0);
        videoPanel.Controls.Add(frameInfo, 0, 1);

        main.RowStyles.Add(new RowStyle(SizeType.Absolute, 52));
        main.RowStyles.Add(new RowStyle(SizeType.Absolute, 51));
        main.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        main.RowStyles.Add(new RowStyle(SizeType.Absolute, 70));
        main.RowStyles.Add(new RowStyle(SizeType.Absolute, 35));
        main.Controls.Add(toolbar, 0, 0);
        main.Controls.Add(settings, 0, 1);
        main.Controls.Add(center, 0, 2);
        main.Controls.Add(videoPanel, 0, 3);
        main.Controls.Add(status, 0, 4);
        Controls.Add(main);
        SetLayout(false);
        FormClosing += (_, _) => StopVideo();
        FormClosed += (_, _) => { Clear(first); Clear(second); DisposePhotos(); };
    }

    private static Label CreateLabel(string text) => new() { Text = text, AutoSize = true, Margin = new Padding(10, 9, 7, 0) };

    private Button CreateButton(string caption, int width, Action command)
    {
        var button = new Button { Text = caption, Width = width, Height = 36, FlatStyle = FlatStyle.Flat, BackColor = Color.White, Margin = new Padding(3, 1, 3, 0) };
        button.Click += (_, _) => { try { command(); } catch (Exception ex) { ShowError(ex); } };
        return button;
    }

    private void SetLayout(bool video)
    {
        isVideo = video;
        photoToolbar.Visible = !video;
        videoToolbar.Visible = video;
        bool blurControls = video && (VideoMode)Volatile.Read(ref selectedMode) == VideoMode.Blur;
        settings.Visible = blurControls;
        main.RowStyles[1].Height = blurControls ? 51 : 0;
        main.RowStyles[3].Height = video ? 70 : 0;
        videoPanel.Visible = video;
        firstTitle.Visible = !video;
        secondTitle.Visible = !video;
        center.RowStyles[1].Height = video ? 0 : 112;
        matchList.Visible = !video;
        preview.Panel2Collapsed = video && (VideoMode)Volatile.Read(ref selectedMode) == VideoMode.Original;
    }

    private static void Clear(PictureBox box)
    {
        var old = box.Image;
        box.Image = null;
        old?.Dispose();
    }

    private static void Put(PictureBox box, Bitmap bitmap)
    {
        var old = box.Image;
        box.Image = bitmap;
        old?.Dispose();
    }

    private void OpenFile()
    {
        using var dialog = new OpenFileDialog
        {
            Title = "Выберите один видеофайл или 4–9 изображений",
            Filter = "Фото и видео|*.jpg;*.jpeg;*.png;*.bmp;*.mp4;*.avi;*.mov;*.mkv;*.wmv|Все файлы|*.*",
            Multiselect = true
        };
        if (dialog.ShowDialog(this) != DialogResult.OK) return;
        string[] paths = dialog.FileNames;
        string[] videoExtensions = [".mp4", ".avi", ".mov", ".mkv", ".wmv"];
        string[] imageExtensions = [".jpg", ".jpeg", ".png", ".bmp"];
        if (paths.Length == 1 && videoExtensions.Contains(Path.GetExtension(paths[0]).ToLowerInvariant()))
        {
            OpenVideo(paths[0]);
            return;
        }
        if (paths.Length is >= 4 and <= 9 && paths.All(p => imageExtensions.Contains(Path.GetExtension(p).ToLowerInvariant())))
        {
            // Нумерация в таблице фиксирована: №1 — первый файл по имени.
            OpenPhotos(paths.OrderBy(p => Path.GetFileName(p), StringComparer.OrdinalIgnoreCase).ToArray());
            return;
        }
        MessageBox.Show(this, "Выберите один видеофайл либо от 4 до 9 фотографий (без смешивания форматов).", "Выбор файлов", MessageBoxButtons.OK, MessageBoxIcon.Information);
    }

    private void DisposePhotos()
    {
        foreach (Mat photo in photos) photo.Dispose();
        photos.Clear();
        photoNames.Clear();
    }

    private void OpenPhotos(string[] paths)
    {
        var loaded = new List<Mat>();
        try
        {
            foreach (string file in paths)
            {
                var photo = Cv2.ImRead(file, ImreadModes.Color);
                if (photo.Empty()) { photo.Dispose(); throw new IOException("Не удалось прочитать файл: " + file); }
                double scale = Math.Min(1.0, 1400.0 / Math.Max(photo.Cols, photo.Rows));
                if (scale < 1)
                {
                    var reduced = new Mat();
                    Cv2.Resize(photo, reduced, new OpenCvSharp.Size(), scale, scale, InterpolationFlags.Area);
                    photo.Dispose();
                    photo = reduced;
                }
                loaded.Add(photo);
            }
        }
        catch
        {
            foreach (var item in loaded) item.Dispose();
            throw;
        }
        StopVideo();
        photoVersion++;
        DisposePhotos();
        photos.AddRange(loaded);
        photoNames.AddRange(paths.Select(Path.GetFileName));
        SetLayout(false);
        matchList.Items.Clear();
        Put(first, FastBitmap.FromBgr(photos[0]));
        Clear(second);
        firstTitle.Text = $"№1 — {photoNames[0]}";
        secondTitle.Text = "Выберите пару для сравнения";
        status.Text = $"Загружено {photos.Count} фотографий. Нумерация по имени файла; нажмите «Найти похожие».";
    }

    private async void ComparePhotos()
    {
        if (photos.Count is < 4 or > 9) { status.Text = "Сначала выберите 4–9 фотографий."; return; }
        int version = photoVersion;
        List<Mat> snapshot = photos.Select(p => p.Clone()).ToList();
        compareButton.Enabled = false;
        status.Text = "Сопоставление фотографий: вычисление признаков ORB…";
        try
        {
            List<PhotoMatch> results = await Task.Run(() => Processing.ComparePhotos(snapshot));
            if (IsDisposed || version != photoVersion) return;
            matchList.Items.Clear();
            foreach (PhotoMatch r in results)
            {
                var item = new ListViewItem($"№{r.First + 1} и №{r.Second + 1}");
                item.SubItems.Add(r.Count.ToString("N0"));
                item.SubItems.Add($"{photoNames[r.First]} — {photoNames[r.Second]}");
                item.Tag = r;
                matchList.Items.Add(item);
            }
            if (results.Count > 0)
            {
                matchList.Items[0].Selected = true;
                ShowSelectedPair();
                status.Text = $"Самая похожая пара: №{results[0].First + 1} и №{results[0].Second + 1}. Совпадений ORB: {results[0].Count}. Сравнено пар: {results.Count}.";
            }
        }
        catch (Exception ex) { if (!IsDisposed) ShowError(ex); }
        finally
        {
            foreach (Mat photo in snapshot) photo.Dispose();
            if (!IsDisposed) compareButton.Enabled = true;
        }
    }

    private void ShowSelectedPair()
    {
        if (matchList.SelectedItems.Count == 0 || matchList.SelectedItems[0].Tag is not PhotoMatch pair) return;
        if (pair.First >= photos.Count || pair.Second >= photos.Count) return;
        Put(first, FastBitmap.FromBgr(photos[pair.First]));
        Put(second, FastBitmap.FromBgr(photos[pair.Second]));
        firstTitle.Text = $"№{pair.First + 1} — {photoNames[pair.First]}";
        secondTitle.Text = $"№{pair.Second + 1} — {photoNames[pair.Second]}";
    }

    private void OpenVideo(string file)
    {
        StopVideo();
        photoVersion++;
        DisposePhotos();
        Clear(first);
        Clear(second);
        videoFile = file;
        selectedMode = (int)VideoMode.Original;
        paused = false;
        playbackFinished = false;
        actualFps = 0;
        lastStatsTick = 0;
        displayedFramesInWindow = 0;
        videoInfo.Text = "Открывается видео: " + Path.GetFileName(file);
        frameInfo.Text = "Кадр: — | Скорость: — кадр/с";
        status.Text = "Воспроизведение начнётся после открытия файла.";
        pauseButton.Text = "Пауза";
        SetLayout(true);
        StartWorker(file);
    }

    private void StartWorker(string file)
    {
        var cts = new CancellationTokenSource();
        playbackCancellation = cts;
        int version = Interlocked.Increment(ref playbackVersion);
        playbackTask = Task.Run(() => VideoLoop(file, version, cts.Token));
    }

    private void StopVideo()
    {
        var old = playbackCancellation;
        var oldTask = playbackTask;
        playbackCancellation = null;
        playbackTask = null;
        Interlocked.Increment(ref playbackVersion);
        old?.Cancel();
        if (old is not null)
        {
            if (oldTask is not null) _ = oldTask.ContinueWith(_ => old.Dispose(), TaskScheduler.Default);
            else old.Dispose();
        }
        paused = false;
        isVideo = false;
    }

    private void RestartVideo()
    {
        if (videoFile is null) return;

        // «Сначала» перематывает только видео. Выбранный режим, картинка фона,
        // сила размытия и положение ползунка остаются без изменений.
        string file = videoFile;
        StopVideo();
        paused = false;
        playbackFinished = false;
        actualFps = 0;
        lastStatsTick = 0;
        displayedFramesInWindow = 0;
        frameInfo.Text = "Кадр: 0 | Скорость: — кадр/с";
        pauseButton.Text = "Пауза";
        SetLayout(true);
        status.Text = "Сначала — текущий эффект: " + ModeName((VideoMode)Volatile.Read(ref selectedMode));
        StartWorker(file);
    }

    private void TogglePause()
    {
        if (!isVideo || playbackCancellation is null) return;
        if (playbackFinished) { RestartVideo(); return; }
        paused = !paused;
        if (!paused)
        {
            // После паузы не учитывать время простоя как задержку между кадрами.
            lastStatsTick = 0;
            displayedFramesInWindow = 0;
            actualFps = 0;
        }
        pauseButton.Text = paused ? "Продолжить" : "Пауза";
        status.Text = paused ? "Видео на паузе." : "Воспроизведение видео";
    }

    private void SetMode(VideoMode mode)
    {
        if (!isVideo) return;
        Volatile.Write(ref selectedMode, (int)mode);
        preview.Panel2Collapsed = mode == VideoMode.Original;
        bool blurControls = mode == VideoMode.Blur;
        settings.Visible = blurControls;
        main.RowStyles[1].Height = blurControls ? 51 : 0;
        if (mode == VideoMode.Original) Clear(second);
        status.Text = "Видео: " + ModeName(mode);
    }

    private void PickBackground()
    {
        if (!isVideo) return;
        using var dialog = new OpenFileDialog { Title = "Выберите изображение для замены фона", Filter = "Изображения|*.jpg;*.jpeg;*.png;*.bmp" };
        if (dialog.ShowDialog(this) != DialogResult.OK) return;
        using (var image = Cv2.ImRead(dialog.FileName, ImreadModes.Color))
            if (image.Empty()) throw new IOException("Выбранное изображение не удалось открыть.");
        Volatile.Write(ref replacementFile, dialog.FileName);
        Interlocked.Increment(ref replacementVersion);
        SetMode(VideoMode.Replace);
    }

    private static string ModeName(VideoMode mode) => mode switch
    {
        VideoMode.Original => "Оригинал",
        VideoMode.Mask => "Вычитание фона",
        VideoMode.Replace => "Замена фона",
        VideoMode.Blur => "Размытие движения",
        _ => "Оптический поток"
    };

    private static string TimeText(double seconds)
    {
        if (!double.IsFinite(seconds) || seconds < 0) seconds = 0;
        var t = TimeSpan.FromSeconds(seconds);
        return t.TotalHours >= 1 ? t.ToString(@"hh\:mm\:ss") : t.ToString(@"mm\:ss");
    }

    private static string CodecText(VideoCapture capture)
    {
        int code = (int)capture.Get(VideoCaptureProperties.FourCC);
        char[] symbols = [ (char)(code & 255), (char)((code >> 8) & 255), (char)((code >> 16) & 255), (char)((code >> 24) & 255) ];
        var name = new string(symbols).Trim('\0', ' ');
        return string.IsNullOrWhiteSpace(name) ? "неизвестен" : name;
    }

    private void PostUi(int version, CancellationToken token, Action action)
    {
        if (token.IsCancellationRequested || IsDisposed || !IsHandleCreated) return;
        try
        {
            BeginInvoke((Action)(() =>
            {
                if (!IsDisposed && !token.IsCancellationRequested && version == Volatile.Read(ref playbackVersion)) action();
            }));
        }
        catch (ObjectDisposedException) { }
        catch (InvalidOperationException) { }
    }

    private void VideoLoop(string file, int version, CancellationToken token)
    {
        try
        {
            using var capture = new VideoCapture(file);
            if (!capture.IsOpened()) throw new IOException("Не удалось открыть видео: " + file);
            long frameCount = Math.Max(0, capture.FrameCount);
            double fps = capture.Fps;
            if (!double.IsFinite(fps) || fps < 1 || fps > 240) fps = 25;
            int nativeWidth = capture.FrameWidth, nativeHeight = capture.FrameHeight;
            double duration = frameCount / fps;
            string codec = CodecText(capture);
            PostUi(version, token, () =>
            {
                videoInfo.Text = $"{Path.GetFileName(file)} | {nativeWidth}×{nativeHeight} | {fps:0.##} FPS | Всего кадров: {(frameCount > 0 ? frameCount.ToString("N0") : "?")} | {TimeText(duration)} | Кодек: {codec}";
            });

            BackgroundSubtractorMOG2 subtractor = BackgroundSubtractorMOG2.Create(300, 16, true);
            using var flowTracker = new Processing.FlowTracker();
            Mat? preparedBackground = null;
            int seenBackgroundVersion = -1;
            int previousMode = -1, previousWidth = -1;
            var clock = Stopwatch.StartNew();
            double frameInterval = 1000.0 / fps;
            double nextDue = 0;
            bool wasPaused = false;
            try
            {
                while (!token.IsCancellationRequested)
                {
                    if (paused)
                    {
                        wasPaused = true;
                        Thread.Sleep(16);
                        continue;
                    }
                    if (wasPaused)
                    {
                        wasPaused = false;
                        nextDue = clock.Elapsed.TotalMilliseconds;
                    }
                    using var full = new Mat();
                    if (!capture.Read(full) || full.Empty()) break;
                    int modeId = Volatile.Read(ref selectedMode);
                    VideoMode mode = (VideoMode)modeId;
                    // Уменьшение автоматически: 720 px для обычных эффектов, 480 px для оптического потока.
                    int limit = mode == VideoMode.Flow ? 480 : 720;
                    using var frame = new Mat();
                    double scale = Math.Min(1, (double)limit / Math.Max(full.Cols, full.Rows));
                    if (scale < 1)
                        Cv2.Resize(full, frame, new OpenCvSharp.Size(), scale, scale, InterpolationFlags.Area);
                    else
                        full.CopyTo(frame);
                    if (modeId != previousMode || limit != previousWidth)
                    {
                        flowTracker.Reset();
                        subtractor.Dispose();
                        subtractor = BackgroundSubtractorMOG2.Create(300, 16, true);
                        previousMode = modeId;
                        previousWidth = limit;
                    }
                    using var mask = new Mat();
                    using var effect = ProcessFrame(frame, mode, subtractor, mask, flowTracker, ref preparedBackground, ref seenBackgroundVersion);
                    long zeroBased = Math.Max(0, (long)capture.Get(VideoCaptureProperties.PosFrames) - 1);
                    QueueFrame(version, token, frame, effect, mode, zeroBased, frameCount);
                    nextDue += frameInterval;
                    double lag = clock.Elapsed.TotalMilliseconds - nextDue;
                    if (!paused && lag > 2 * frameInterval)
                    {
                        if (mode != VideoMode.Flow)
                        {
                            // Для обычного видео можно пропустить старые кадры,
                            // чтобы изображение не отставало от реального времени.
                            int skip = Math.Min(4, (int)(lag / frameInterval));
                            for (int i = 0; i < skip && !token.IsCancellationRequested; i++)
                            {
                                if (!capture.Grab()) break;
                            }
                        }
                        // В режиме Flow кадры НЕ пропускаются: векторы движения
                        // должны сравниваться между соседними кадрами, иначе
                        // появляются резкие скачки («импульсы»).
                        nextDue = clock.Elapsed.TotalMilliseconds;
                    }
                    else
                    {
                        double delay = nextDue - clock.Elapsed.TotalMilliseconds;
                        if (!paused && delay > 2) Thread.Sleep((int)Math.Min(delay, 100));
                    }
                }
            }
            finally
            {
                preparedBackground?.Dispose();
                subtractor.Dispose();
            }
            PostUi(version, token, () => { playbackFinished = true; status.Text = "Воспроизведение завершено. Нажмите «Сначала» для повторного запуска."; pauseButton.Text = "Сначала"; });
        }
        catch (Exception ex)
        {
            PostUi(version, token, () => ShowError(ex));
        }
    }

    private Mat? ProcessFrame(Mat frame, VideoMode mode, BackgroundSubtractorMOG2 subtractor, Mat mask,
        Processing.FlowTracker flowTracker, ref Mat? preparedBackground, ref int seenBackgroundVersion)
    {
        if (mode == VideoMode.Original) return null;
        if (mode == VideoMode.Flow) return flowTracker.Render(frame);
        subtractor.Apply(frame, mask);
        Processing.CleanForeground(mask);
        if (mode == VideoMode.Mask) return Processing.MaskView(mask);
        if (mode == VideoMode.Blur) return Processing.BlurMotion(frame, mask, Volatile.Read(ref blurStrength));
        int bgVersion = Volatile.Read(ref replacementVersion);
        if (bgVersion != seenBackgroundVersion || preparedBackground is null || (preparedBackground.Cols != frame.Cols || preparedBackground.Rows != frame.Rows))
        {
            preparedBackground?.Dispose();
            preparedBackground = null;
            string? path = Volatile.Read(ref replacementFile);
            if (path is not null)
            {
                using var replacement = Cv2.ImRead(path, ImreadModes.Color);
                if (!replacement.Empty())
                {
                    preparedBackground = new Mat();
                    Cv2.Resize(replacement, preparedBackground, frame.Size(), 0, 0, InterpolationFlags.Linear);
                }
            }
            seenBackgroundVersion = bgVersion;
        }
        return preparedBackground is not null ? Processing.ReplaceBackground(frame, mask, preparedBackground) : frame.Clone();
    }

    private void QueueFrame(int version, CancellationToken token, Mat frame, Mat? effect, VideoMode mode,
        long zeroBasedIndex, long count)
    {
        if (Interlocked.CompareExchange(ref pendingUiFrame, 1, 0) != 0) return;
        Bitmap? left = null, right = null;
        try
        {
            left = FastBitmap.FromBgr(frame);
            if (effect is not null) right = FastBitmap.FromBgr(effect);
            if (token.IsCancellationRequested || !IsHandleCreated || IsDisposed)
            {
                left.Dispose(); right?.Dispose();
                Interlocked.Exchange(ref pendingUiFrame, 0);
                return;
            }
            Bitmap primary = left;
            Bitmap? result = right;
            BeginInvoke((Action)(() =>
            {
                try
                {
                    if (!IsDisposed && !token.IsCancellationRequested && version == Volatile.Read(ref playbackVersion))
                    {
                        Put(first, primary);
                        primary = null!;
                        if (result is not null && mode != VideoMode.Original)
                        {
                            Put(second, result);
                            result = null;
                        }
                        // Частоту считаем по количеству реально показанных кадров, а не по одному интервалу.
                        // Текст обновляем 4 раза в секунду, не заставляя Label перерисовываться 25 раз/с.
                        long tick = Stopwatch.GetTimestamp();
                        if (lastStatsTick == 0) lastStatsTick = tick;
                        displayedFramesInWindow++;
                        double interval = (tick - lastStatsTick) / (double)Stopwatch.Frequency;
                        if (interval >= 0.25)
                        {
                            double sampleFps = displayedFramesInWindow / interval;
                            actualFps = actualFps == 0 ? sampleFps : actualFps * 0.65 + sampleFps * 0.35;
                            displayedFramesInWindow = 0;
                            lastStatsTick = tick;
                            string newText = $"Кадр: {zeroBasedIndex + 1:N0} / {(count > 0 ? count.ToString("N0") : "?")}   |   Скорость: {actualFps:0.0} кадр/с";
                            if (frameInfo.Text != newText) frameInfo.Text = newText;
                        }
                    }
                }
                finally
                {
                    primary?.Dispose();
                    result?.Dispose();
                    Interlocked.Exchange(ref pendingUiFrame, 0);
                }
            }));
        }
        catch
        {
            left?.Dispose(); right?.Dispose();
            Interlocked.Exchange(ref pendingUiFrame, 0);
            throw;
        }
    }

    private void ShowError(Exception ex)
    {
        status.Text = "Ошибка: " + ex.Message;
        MessageBox.Show(this, ex.Message, "Ошибка", MessageBoxButtons.OK, MessageBoxIcon.Error);
    }
}
