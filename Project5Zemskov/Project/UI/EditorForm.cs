using System.Globalization;
using OpenCvSharp;
using Project5Zemskov.Core;

namespace Project5Zemskov.UI;

internal sealed class EditorForm : Form
{
    private static readonly Color ToolbarColor = Color.FromArgb(236, 240, 246);
    private static readonly Color PanelColor = Color.FromArgb(248, 249, 252);
    private static readonly Color StatusColor = Color.FromArgb(230, 236, 243);
    private const string PhotoFilter = "Изображения|*.jpg;*.jpeg;*.png;*.bmp;*.webp";
    private const string VideoFilter = "Видеофайлы|*.mp4;*.avi;*.mov;*.mkv;*.wmv;*.webm|Все файлы|*.*";

    private readonly PictureBox preview = new()
    {
        Dock = DockStyle.Fill,
        SizeMode = PictureBoxSizeMode.Zoom,
        BackColor = Color.FromArgb(29, 35, 43),
        Margin = new Padding(0)
    };
    private readonly ListView results = CreateList();
    private readonly ListView profiles = CreateList();
    private readonly TextBox profileName = new() { Dock = DockStyle.Fill, MaxLength = 60, PlaceholderText = "Имя профиля" };
    private readonly NumericUpDown cameraNumber = new() { Width = 51, Maximum = 99, Margin = new Padding(4, 7, 8, 0) };
    private readonly Label source = CreateLabel("Изображение или видео", PanelColor);
    private readonly Label status = CreateLabel("Добавьте профиль или выберите источник для распознавания.", StatusColor);
    private readonly Button openPhoto;
    private readonly Button openVideo;
    private readonly Button openDemo;
    private readonly Button openCamera;
    private readonly Button stop;
    private readonly Button addProfile;
    private readonly Button deleteProfile;
    private readonly ProfileDatabase database;
    private readonly FaceProcessor processor;
    private CancellationTokenSource? runningJob;
    private bool closing;

    public EditorForm()
    {
        string databasePath = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "Project5Zemskov", "profiles.json");
        database = new ProfileDatabase(databasePath);

        Text = "Распознавание и анализ лиц";
        ClientSize = new System.Drawing.Size(1180, 740);
        MinimumSize = new System.Drawing.Size(940, 585);
        AutoScaleMode = AutoScaleMode.Dpi;
        StartPosition = FormStartPosition.CenterScreen;
        Font = new Font("Segoe UI", 10);

        openPhoto = CreateButton("Открыть фото", 136, OpenPhoto);
        openVideo = CreateButton("Открыть видео", 144, OpenVideo);
        openDemo = CreateButton("Демо-видео", 120, () =>
            StartVideo(Path.Combine(AppContext.BaseDirectory, "Demo", "6582-193379355.mp4"), 0));
        openCamera = CreateButton("Веб-камера", 122, () => StartVideo(null, (int)cameraNumber.Value));
        stop = CreateButton("Остановить", 116, Stop);
        addProfile = CreateButton("Добавить фото", 136, AddProfile);
        deleteProfile = CreateButton("Удалить профиль", 151, DeleteProfile);

        Controls.Add(BuildLayout(databasePath));
        profiles.SelectedIndexChanged += (_, _) => UpdateControls();
        profiles.ItemActivate += (_, _) =>
        {
            if (profiles.SelectedItems.Count == 1)
                profileName.Text = profiles.SelectedItems[0].Text;
        };
        RefreshProfiles();
        processor = new FaceProcessor(Path.Combine(AppContext.BaseDirectory, "Models"));
    }

    private Control BuildLayout(string databasePath)
    {
        var toolbar = new FlowLayoutPanel
        {
            Dock = DockStyle.Fill,
            WrapContents = false,
            BackColor = ToolbarColor,
            Padding = new Padding(7, 6, 5, 0),
            Margin = new Padding(0)
        };
        toolbar.Controls.AddRange([openPhoto, openVideo, openDemo, openCamera,
            new Label { Text = "№", AutoSize = true, Margin = new Padding(5, 10, 0, 0) },
            cameraNumber, stop]);

        results.Columns.Add("Лицо", 58);
        results.Columns.Add("Результат", 325);
        results.Columns.Add("Сходство", 110);

        var left = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 3, Margin = new Padding(0) };
        left.RowStyles.Add(new RowStyle(SizeType.Absolute, 32));
        left.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        left.RowStyles.Add(new RowStyle(SizeType.Absolute, 143));
        left.Controls.Add(source, 0, 0);
        left.Controls.Add(preview, 0, 1);
        left.Controls.Add(results, 0, 2);

        profiles.Columns.Add("Имя", 228);
        profiles.Columns.Add("Образцы", 74);

        var profileActions = new FlowLayoutPanel { Dock = DockStyle.Fill, WrapContents = false, Margin = new Padding(0), Padding = new Padding(3, 4, 0, 0) };
        profileActions.Controls.AddRange([addProfile, deleteProfile]);

        var right = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 5, BackColor = PanelColor, Padding = new Padding(6, 0, 6, 0), Margin = new Padding(0) };
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 32));
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 37));
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 49));
        right.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 45));
        right.Controls.Add(CreateLabel("База лиц", PanelColor), 0, 0);
        right.Controls.Add(profileName, 0, 1);
        right.Controls.Add(profileActions, 0, 2);
        right.Controls.Add(profiles, 0, 3);
        var location = CreateLabel(@"База в %LOCALAPPDATA%\Project5Zemskov", PanelColor);
        var tip = new ToolTip();
        tip.SetToolTip(location, databasePath);
        Disposed += (_, _) => tip.Dispose();
        right.Controls.Add(location, 0, 4);

        var body = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 2, RowCount = 1, Margin = new Padding(0) };
        body.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
        body.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 330));
        body.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        body.Controls.Add(left, 0, 0);
        body.Controls.Add(right, 1, 0);

        var layout = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 3 };
        layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 51));
        layout.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        layout.RowStyles.Add(new RowStyle(SizeType.Absolute, 35));
        layout.Controls.Add(toolbar, 0, 0);
        layout.Controls.Add(body, 0, 1);
        layout.Controls.Add(status, 0, 2);
        return layout;
    }

    private static Label CreateLabel(string text, Color background) => new()
    {
        Text = text, BackColor = background, Dock = DockStyle.Fill, Margin = new Padding(0),
        Padding = new Padding(10, 0, 6, 0), TextAlign = ContentAlignment.MiddleLeft, AutoEllipsis = true
    };

    private static ListView CreateList() => new()
    {
        Dock = DockStyle.Fill, View = View.Details, FullRowSelect = true, GridLines = true,
        MultiSelect = false, HideSelection = false, Margin = new Padding(0)
    };

    private Button CreateButton(string label, int width, Func<Task> command)
    {
        var button = new Button
        {
            Text = label, Width = width, Height = 36, FlatStyle = FlatStyle.Flat,
            BackColor = Color.White, Margin = new Padding(3, 1, 3, 0)
        };
        button.Click += async (_, _) =>
        {
            try
            {
                await command();
            }
            catch (Exception ex)
            {
                status.Text = ex.Message;
                MessageBox.Show(this, ex.Message, "Ошибка", MessageBoxButtons.OK, MessageBoxIcon.Warning);
            }
        };
        return button;
    }

    private void UpdateControls()
    {
        bool idle = runningJob is null;
        openPhoto.Enabled = openVideo.Enabled = openDemo.Enabled = openCamera.Enabled = idle;
        cameraNumber.Enabled = profileName.Enabled = addProfile.Enabled = idle;
        deleteProfile.Enabled = idle && profiles.SelectedItems.Count == 1;
        stop.Enabled = runningJob is { IsCancellationRequested: false };
    }

    private void RefreshProfiles(Guid? selectedId = null)
    {
        profiles.BeginUpdate();
        try
        {
            profiles.Items.Clear();
            foreach (var profile in database.Profiles.OrderBy(value => value.Name, StringComparer.CurrentCultureIgnoreCase))
            {
                var item = profiles.Items.Add(profile.Name);
                item.SubItems.Add(profile.Embeddings.Length.ToString(CultureInfo.CurrentCulture));
                item.Tag = profile;
                if (profile.Id == selectedId)
                    item.Selected = true;
            }
        }
        finally
        {
            profiles.EndUpdate();
        }

        UpdateControls();
    }

    private Task AddProfile()
    {
        string name = ProfileDatabase.ValidateName(profileName.Text);
        using var dialog = new OpenFileDialog { Title = "Выберите фото с одним лицом на каждом снимке", Filter = PhotoFilter, Multiselect = true };
        if (dialog.ShowDialog(this) != DialogResult.OK)
            return Task.CompletedTask;

        string[] paths = dialog.FileNames;
        status.Text = "Проверка фотографий профиля…";
        return RunJob(async token =>
        {
            var data = await Task.Run(() =>
            {
                var embeddings = new List<float[]>(paths.Length);
                Bitmap? bitmap = null;
                try
                {
                    foreach (string path in paths)
                    {
                        token.ThrowIfCancellationRequested();
                        using var image = FaceProcessor.LoadPhoto(path);
                        FaceSample face;
                        try
                        {
                            face = processor.RequireSingleFace(image);
                        }
                        catch (InvalidDataException ex)
                        {
                            throw new InvalidDataException(Path.GetFileName(path) + " — " + ex.Message, ex);
                        }

                        embeddings.Add(face.Embedding);
                        if (bitmap is null)
                            bitmap = PreviewRenderer.Render(image, [new(face.Bounds, name, true, face.Landmarks)]);
                    }

                    token.ThrowIfCancellationRequested();
                    var profile = database.AddSamples(name, embeddings);
                    return (profile, bitmap!);
                }
                catch
                {
                    bitmap?.Dispose();
                    throw;
                }
            }, token);

            SetPreview(data.Item2);
            source.Text = "Профиль — " + Path.GetFileName(paths[0]);
            results.Items.Clear();
            RefreshProfiles(data.profile.Id);
            profileName.Text = data.profile.Name;
            status.Text = $"Профиль «{data.profile.Name}» сохранён. Образцов: {data.profile.Embeddings.Length}.";
        });
    }

    private Task DeleteProfile()
    {
        if (profiles.SelectedItems.Count != 1)
            return Task.CompletedTask;

        var profile = (FaceProfile)profiles.SelectedItems[0].Tag!;
        if (MessageBox.Show(this, $"Удалить профиль «{profile.Name}» и все его образцы?",
                "Удаление профиля", MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes)
            return Task.CompletedTask;

        database.Delete(profile.Id);
        RefreshProfiles();
        profileName.Clear();
        results.Items.Clear();
        SetPreview(null);
        source.Text = "Изображение или видео";
        status.Text = $"Профиль «{profile.Name}» удалён.";
        return Task.CompletedTask;
    }

    private Task OpenPhoto()
    {
        using var dialog = new OpenFileDialog { Title = "Выберите фотографию для распознавания", Filter = PhotoFilter };
        if (dialog.ShowDialog(this) != DialogResult.OK)
            return Task.CompletedTask;

        string path = dialog.FileName;
        status.Text = "Анализ фотографии…";
        return RunJob(token => Task.Run(async () =>
        {
            token.ThrowIfCancellationRequested();
            using var image = FaceProcessor.LoadPhoto(path);
            var faces = VideoRecognition.Recognize(image, processor, database.Profiles);
            await PublishFrame(image, faces, Path.GetFileName(path), null, token);
        }, token));
    }

    private Task OpenVideo()
    {
        using var dialog = new OpenFileDialog { Title = "Выберите видео для распознавания", Filter = VideoFilter };
        return dialog.ShowDialog(this) == DialogResult.OK
            ? StartVideo(dialog.FileName, 0)
            : Task.CompletedTask;
    }

    private Task StartVideo(string? path, int cameraIndex)
    {
        string title = path is null ? $"Веб-камера №{cameraIndex}" : Path.GetFileName(path);
        status.Text = "Открытие источника…";
        return RunJob(async token =>
        {
            await Task.Run(async () =>
            {
                using var capture = new VideoCapture();
                bool opened = path is null
                    ? capture.Open(cameraIndex, VideoCaptureAPIs.DSHOW)
                    : capture.Open(path, VideoCaptureAPIs.FFMPEG);
                if (!opened)
                {
                    throw new IOException(path is null
                        ? "Не удалось открыть веб-камеру. Проверьте её номер и разрешение на доступ или откройте видеофайл."
                        : "Не удалось открыть видеофайл. Проверьте формат и доступ к файлу.");
                }

                if (path is null)
                {
                    capture.Set(VideoCaptureProperties.FrameWidth, 640);
                    capture.Set(VideoCaptureProperties.FrameHeight, 480);
                }

                await VideoRecognition.Run(capture, path is not null, processor, database.Profiles,
                    (frame, faces, number) => PublishFrame(frame, faces, title, number, token), token);
            }, token);
            status.Text = token.IsCancellationRequested ? "Обработка остановлена." : "Видео обработано до конца.";
        });
    }

    private async Task PublishFrame(Mat image, IReadOnlyList<RecognizedFace> faces, string title, long? number, CancellationToken token)
    {
        bool showNumbers = faces.Count > 1;
        var overlays = faces.Select((face, index) =>
            new PreviewFace(face.Face.Bounds,
                showNumbers ? (index + 1).ToString(CultureInfo.CurrentCulture) : face.Match.Label,
                face.Match.Recognized)).ToArray();
        Bitmap? bitmap = PreviewRenderer.Render(image, overlays);
        try
        {
            await InvokeAsync(() =>
            {
                if (token.IsCancellationRequested)
                    return;

                SetPreview(bitmap);
                bitmap = null;
                source.Text = number.HasValue ? $"{title} — кадр {number}" : title;
                results.BeginUpdate();
                try
                {
                    results.Items.Clear();
                    for (int i = 0; i < faces.Count; i++)
                    {
                        FaceMatch match = faces[i].Match;
                        var item = results.Items.Add((i + 1).ToString(CultureInfo.CurrentCulture));
                        item.SubItems.Add(match.Label);
                        item.SubItems.Add(match.Similarity?.ToString("F3", CultureInfo.GetCultureInfo("ru-RU")) ?? "—");
                        item.ForeColor = match.Recognized ? Color.DarkGreen : Color.SaddleBrown;
                    }
                }
                finally
                {
                    results.EndUpdate();
                }

                status.Text = faces.Count == 0
                    ? "Лица не обнаружены."
                    : $"Найдено лиц: {faces.Count}   |   Распознано: {faces.Count(face => face.Match.Recognized)}";
            });
        }
        finally
        {
            bitmap?.Dispose();
        }
    }

    private void SetPreview(Bitmap? bitmap)
    {
        var previous = preview.Image;
        preview.Image = bitmap;
        previous?.Dispose();
    }

    private async Task RunJob(Func<CancellationToken, Task> work)
    {
        using var cancellation = new CancellationTokenSource();
        runningJob = cancellation;
        UpdateControls();
        try
        {
            await work(cancellation.Token);
        }
        catch (OperationCanceledException) when (cancellation.IsCancellationRequested)
        {
            status.Text = "Обработка остановлена.";
        }
        catch (Exception) when (closing)
        {
        }
        finally
        {
            runningJob = null;
            UpdateControls();
            if (closing)
                Close();
        }
    }

    private Task Stop()
    {
        runningJob?.Cancel();
        status.Text = "Остановка обработки…";
        UpdateControls();
        return Task.CompletedTask;
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        base.OnFormClosing(e);
        if (runningJob is null)
            return;

        closing = true;
        runningJob.Cancel();
        e.Cancel = true;
    }

    protected override void OnFormClosed(FormClosedEventArgs e)
    {
        SetPreview(null);
        processor.Dispose();
        base.OnFormClosed(e);
    }
}
