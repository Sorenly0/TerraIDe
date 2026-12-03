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
    private readonly Label source = CreateLabel("Изображение или видео", PanelColor);
    private readonly Label status = CreateLabel("Добавьте профиль или выберите источник для распознавания.", StatusColor);
    private readonly Button openVideo;
    private readonly Button openDemo;
    private readonly Button playPause;
    private readonly Button seekBack;
    private readonly Button seekForward;
    private readonly Button createProfile;
    private readonly Button addSamples;
    private readonly Button renameProfile;
    private readonly Button deleteProfile;
    private readonly ProfileDatabase database;
    private readonly FaceProcessor processor;
    private CancellationTokenSource? runningJob;
    private string? videoPath;
    private VideoPosition position = new(-1, 0, VideoRecognition.DefaultFramesPerSecond);
    private long? requestedFrame;
    private PlaybackRequest? pendingPlayback;
    private bool readingVideo;
    private bool playing;
    private bool reachedEnd;
    private bool closing;

    private readonly record struct PlaybackRequest(string Path, long Frame, bool Play);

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

        openVideo = CreateButton("Открыть видео", 144, OpenVideo);
        openDemo = CreateButton("Демо-видео", 120, () =>
            StartVideo(Path.Combine(AppContext.BaseDirectory, "Demo", "6582-193379355.mp4")));
        playPause = CreateButton("Старт", 120, TogglePlayback);
        seekBack = CreateButton("Назад 5 с", 111, () => Seek(-5));
        seekForward = CreateButton("Вперёд 5 с", 111, () => Seek(5));
        createProfile = CreateButton("Создать профиль", 148, () => RegisterPhotos(null));
        addSamples = CreateButton("Добавить образцы", 151, () =>
            SelectedProfile is { } profile ? RegisterPhotos(profile.Id) : Task.CompletedTask);
        renameProfile = CreateButton("Переименовать", 152, RenameProfile);
        deleteProfile = CreateButton("Удалить профиль", 148, DeleteProfile);

        Controls.Add(BuildLayout(databasePath));
        profiles.SelectedIndexChanged += (_, _) => UpdateControls();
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
        toolbar.Controls.AddRange([openVideo, openDemo, playPause, seekBack, seekForward]);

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

        profiles.Columns.Add("Профиль", 228);
        profiles.Columns.Add("Образцы", 74);

        var profileActions = new FlowLayoutPanel
        {
            Dock = DockStyle.Fill,
            WrapContents = false,
            Margin = new Padding(0),
            Padding = new Padding(3, 4, 0, 0)
        };
        profileActions.Controls.AddRange([createProfile, addSamples]);

        var right = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 5, BackColor = PanelColor, Padding = new Padding(6, 0, 6, 0), Margin = new Padding(0) };
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 32));
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 49));
        right.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 44));
        right.RowStyles.Add(new RowStyle(SizeType.Absolute, 45));
        right.Controls.Add(CreateLabel("База лиц", PanelColor), 0, 0);
        right.Controls.Add(profileActions, 0, 1);
        right.Controls.Add(profiles, 0, 2);
        var editActions = new FlowLayoutPanel
        {
            Dock = DockStyle.Fill,
            WrapContents = false,
            Margin = new Padding(0),
            Padding = new Padding(3, 3, 0, 0)
        };
        editActions.Controls.AddRange([renameProfile, deleteProfile]);
        right.Controls.Add(editActions, 0, 3);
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

    private FaceProfile? SelectedProfile =>
        profiles.SelectedItems.Count == 1 ? (FaceProfile)profiles.SelectedItems[0].Tag! : null;

    private void UpdateControls()
    {
        bool registering = runningJob is not null && !readingVideo;
        bool canEditProfiles = runningJob is null && !readingVideo;
        openVideo.Enabled = openDemo.Enabled = !registering;
        createProfile.Enabled = canEditProfiles;
        addSamples.Enabled = renameProfile.Enabled = deleteProfile.Enabled = canEditProfiles && SelectedProfile is not null;
        playPause.Enabled = !registering && videoPath is not null;
        playPause.Text = playing ? "Пауза" : "Старт";
        seekBack.Enabled = seekForward.Enabled = playPause.Enabled && position.Index >= 0;
    }

    private void RefreshProfiles(Guid? selectedId = null)
    {
        profiles.BeginUpdate();
        try
        {
            profiles.Items.Clear();
            foreach (var profile in database.Profiles)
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

    private Task RegisterPhotos(Guid? profileId)
    {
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
                            bitmap = PreviewRenderer.Render(image, [new(face.Bounds, "Образец", true, face.Landmarks)]);
                    }

                    token.ThrowIfCancellationRequested();
                    var profile = profileId is Guid id
                        ? database.AddSamples(id, embeddings)
                        : database.CreateProfile(embeddings);
                    return (Profile: profile, Preview: bitmap!);
                }
                catch
                {
                    bitmap?.Dispose();
                    throw;
                }
            }, token);

            SetPreview(data.Preview);
            source.Text = "Образец профиля — " + Path.GetFileName(paths[0]);
            results.Items.Clear();
            RefreshProfiles(data.Profile.Id);
            status.Text = $"Сохранён профиль «{data.Profile.Name}». Образцов: {data.Profile.Embeddings.Length}.";
        });
    }

    private Task RenameProfile()
    {
        if (SelectedProfile is not { } profile)
            return Task.CompletedTask;

        using var dialog = new Form
        {
            Text = "Переименование профиля",
            ClientSize = new System.Drawing.Size(420, 130),
            StartPosition = FormStartPosition.CenterParent,
            FormBorderStyle = FormBorderStyle.FixedDialog,
            MaximizeBox = false,
            MinimizeBox = false,
            ShowInTaskbar = false,
            Font = Font
        };
        var prompt = new Label { Text = "Название профиля", AutoSize = true, Left = 12, Top = 10 };
        var name = new TextBox { Text = profile.Name, MaxLength = 60, Left = 12, Top = 33, Width = 396 };
        var validation = new Label { AutoEllipsis = true, ForeColor = Color.Firebrick, Left = 12, Top = 62, Width = 396 };
        var save = new Button { Text = "Сохранить", Left = 198, Top = 89, Width = 102, Height = 29 };
        var cancel = new Button { Text = "Отмена", Left = 306, Top = 89, Width = 102, Height = 29, DialogResult = DialogResult.Cancel };
        dialog.Controls.AddRange([prompt, name, validation, save, cancel]);
        dialog.AcceptButton = save;
        dialog.CancelButton = cancel;
        dialog.Shown += (_, _) => { name.Focus(); name.SelectAll(); };
        FaceProfile? updated = null;
        save.Click += (_, _) =>
        {
            try
            {
                updated = database.Rename(profile.Id, name.Text);
                dialog.DialogResult = DialogResult.OK;
            }
            catch (Exception ex) when (ex is IOException or InvalidDataException or UnauthorizedAccessException)
            {
                validation.Text = ex.Message;
                name.Focus();
            }
        };

        if (dialog.ShowDialog(this) == DialogResult.OK && updated is not null)
        {
            RefreshProfiles(updated.Id);
            if (updated.Name != profile.Name)
            {
                results.Items.Clear();
                SetPreview(null);
                source.Text = "Изображение или видео";
                status.Text = $"Профиль переименован в «{updated.Name}».";
            }
        }

        return Task.CompletedTask;
    }

    private Task DeleteProfile()
    {
        if (SelectedProfile is not { } profile)
            return Task.CompletedTask;

        if (MessageBox.Show(this, $"Удалить профиль «{profile.Name}» и все его образцы?",
                "Удаление профиля", MessageBoxButtons.YesNo, MessageBoxIcon.Question) != DialogResult.Yes)
            return Task.CompletedTask;

        database.Delete(profile.Id);
        RefreshProfiles();
        results.Items.Clear();
        SetPreview(null);
        source.Text = "Изображение или видео";
        status.Text = $"Профиль «{profile.Name}» удалён.";
        return Task.CompletedTask;
    }

    private Task OpenVideo()
    {
        using var dialog = new OpenFileDialog { Title = "Выберите видео для распознавания", Filter = VideoFilter };
        return dialog.ShowDialog(this) == DialogResult.OK
            ? StartVideo(dialog.FileName)
            : Task.CompletedTask;
    }

    private Task StartVideo(string path)
    {
        videoPath = path;
        position = new VideoPosition(-1, 0, VideoRecognition.DefaultFramesPerSecond);
        source.Text = Path.GetFileName(path);
        SetPreview(null);
        results.Items.Clear();
        status.Text = "Открытие видео…";
        return RequestPlayback(path, 0, play: true);
    }

    private Task TogglePlayback()
    {
        if (videoPath is not { } path)
            return Task.CompletedTask;

        if (!playing)
        {
            bool atLastFrame = position.FrameCount > 0 && position.Index >= position.FrameCount - 1;
            long frame = requestedFrame ?? (reachedEnd || atLastFrame ? 0 : position.Index + 1);
            status.Text = "Воспроизведение…";
            return RequestPlayback(path, frame, play: true);
        }

        status.Text = "Пауза.";
        if (requestedFrame is long target)
            return RequestPlayback(path, target, play: false);

        playing = false;
        pendingPlayback = null;
        runningJob?.Cancel();
        UpdateControls();
        return Task.CompletedTask;
    }

    private Task Seek(int seconds)
    {
        if (videoPath is not { } path)
            return Task.CompletedTask;

        long origin = requestedFrame ?? Math.Max(0, position.Index);
        long shift = (long)Math.Round(seconds * position.FramesPerSecond);
        long lastFrame = position.FrameCount > 0 ? position.FrameCount - 1 : long.MaxValue;
        long frame = Math.Clamp(origin + shift, 0, lastFrame);
        status.Text = "Переход к кадру…";
        return RequestPlayback(path, frame, playing);
    }

    private Task RequestPlayback(string path, long frame, bool play)
    {
        requestedFrame = frame;
        pendingPlayback = new PlaybackRequest(path, frame, play);
        playing = play;
        reachedEnd = false;
        if (!readingVideo)
            return ProcessPlayback();

        runningJob?.Cancel();
        UpdateControls();
        return Task.CompletedTask;
    }

    private async Task ProcessPlayback()
    {
        readingVideo = true;
        try
        {
            while (!closing && pendingPlayback is { } request)
            {
                pendingPlayback = null;
                await RunJob(async token =>
                {
                    string title = Path.GetFileName(request.Path);
                    await Task.Run(async () =>
                    {
                        using var capture = new VideoCapture(request.Path, VideoCaptureAPIs.FFMPEG);
                        if (!capture.IsOpened())
                            throw new IOException("Не удалось открыть видеофайл. Проверьте формат и доступ к файлу.");

                        await VideoRecognition.Run(capture, request.Frame, request.Play, processor, database.Profiles,
                            (frame, faces, nextPosition) => PublishFrame(frame, faces, title, nextPosition, token), token);
                    }, token);

                    if (request.Play && !token.IsCancellationRequested)
                    {
                        playing = false;
                        reachedEnd = true;
                        status.Text = "Видео обработано до конца.";
                    }
                });
            }
        }
        catch
        {
            playing = false;
            requestedFrame = null;
            throw;
        }
        finally
        {
            readingVideo = false;
            if (!closing)
                UpdateControls();
        }
    }

    private async Task PublishFrame(
        Mat image, IReadOnlyList<RecognizedFace> faces, string title, VideoPosition nextPosition, CancellationToken token)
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
                bool firstFrame = position.Index < 0;
                position = nextPosition;
                requestedFrame = null;
                if (firstFrame)
                    UpdateControls();
                source.Text = $"{title} — кадр {position.Index + 1}";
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

                string summary = faces.Count == 0
                    ? "Лица не обнаружены."
                    : $"Найдено лиц: {faces.Count}   |   Распознано: {faces.Count(face => face.Match.Recognized)}";
                status.Text = playing ? summary : $"Пауза. {summary}";
            }).ConfigureAwait(false);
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
        catch (Exception) when (cancellation.IsCancellationRequested)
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
