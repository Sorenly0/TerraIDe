using System.Diagnostics;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.Win32;
using System.Windows.Forms;
using System.Drawing;

namespace TerraSync;
internal enum SyncMode { Confirm, Download, Manual, Automatic }
internal sealed record Repo(string Folder, string Remote, string Branch, string Account, SyncMode Mode, int Interval);
internal sealed record Config(List<Repo> Repos, bool Startup = false);
internal static class Store
{
    internal static readonly string Root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "TerraSync");
    internal static string Settings => Path.Combine(Root, "settings-v31.json");
    internal static string LogFile => Path.Combine(Root, "Status.txt");
    internal static Config Load()
    {
        Directory.CreateDirectory(Root);
        if (File.Exists(Settings))
            return JsonSerializer.Deserialize<Config>(File.ReadAllText(Settings)) ?? new(new());
        var old = Path.Combine(Root, "settings.json");
        if (File.Exists(old))
        {
            using var json = JsonDocument.Parse(File.ReadAllText(old));
            var v = json.RootElement;
            var folder = v.GetProperty("Repo").GetString() ?? "";
            var remote = v.GetProperty("Remote").GetString() ?? "";
            var interval = v.TryGetProperty("Interval", out var i) ? Math.Clamp(i.GetInt32(), 15, 3600) : 60;
            if (Directory.Exists(folder) && Git.SafeRemote(remote, out _))
                return new(new() { new(folder, remote, "", "", SyncMode.Confirm, interval) });
        }
        return new(new());
    }
    internal static void Save(Config value)
    {
        Directory.CreateDirectory(Root);
        var temp = Settings + ".tmp";
        File.WriteAllText(temp, JsonSerializer.Serialize(value, new JsonSerializerOptions { WriteIndented = true }));
        File.Move(temp, Settings, true);
    }
    internal static void Log(string value)
    {
        try
        {
            Directory.CreateDirectory(Root);
            if (File.Exists(LogFile) && new FileInfo(LogFile).Length > 500000) File.Move(LogFile, LogFile + ".old", true);
            File.AppendAllText(LogFile, DateTime.Now.ToString("s") + " | " + value.Replace("\r", " ").Replace("\n", " ") + Environment.NewLine);
        } catch { }
    }
}
internal static class Git
{
    static string Exe => new[] {
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ProgramFiles), "Git", "cmd", "git.exe"),
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "Git", "cmd", "git.exe")
    }.FirstOrDefault(File.Exists) ?? "git.exe";
    internal static bool SafeRemote(string raw, out string clean)
    {
        clean = "";
        if (!Uri.TryCreate(raw.Trim(), UriKind.Absolute, out var uri) || uri.Scheme != "https" || !uri.Host.Equals("github.com", StringComparison.OrdinalIgnoreCase) || !uri.IsDefaultPort || uri.UserInfo.Length != 0 || uri.Query.Length != 0 || uri.Fragment.Length != 0) return false;
        var p = uri.AbsolutePath.Trim('/');
        if (!Regex.IsMatch(p, @"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")) return false;
        clean = "https://github.com/" + p.TrimEnd('/') ;
        if (!clean.EndsWith(".git", StringComparison.OrdinalIgnoreCase)) clean += ".git";
        return true;
    }
    internal static string AccountUrl(Repo r)
    {
        if (!SafeRemote(r.Remote, out var clean)) throw new InvalidOperationException("Требуется HTTPS-адрес GitHub без токена.");
        if (r.Account.Length == 0) return clean;
        if (!Regex.IsMatch(r.Account, @"^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$")) throw new InvalidOperationException("Некорректный GitHub login.");
        return clean.Replace("https://github.com/", "https://" + r.Account + "@github.com/");
    }
    internal static async Task<string> Run(string folder, string account, bool interactive, params string[] args)
    {
        var p = new ProcessStartInfo(Exe) { UseShellExecute = false, CreateNoWindow = true, RedirectStandardOutput = true, RedirectStandardError = true, StandardOutputEncoding = Encoding.UTF8, StandardErrorEncoding = Encoding.UTF8 };
        foreach (var a in new[] { "--literal-pathspecs", "-C", folder, "-c", "core.fsmonitor=false", "-c", "core.hooksPath=NUL", "-c", "credential.helper=", "-c", "credential.helper=manager", "-c", "credential.interactive=" + (interactive ? "true" : "false") }) p.ArgumentList.Add(a);
        if (!string.IsNullOrWhiteSpace(account)) { p.ArgumentList.Add("-c"); p.ArgumentList.Add("credential.https://github.com.username=" + account); }
        foreach (var a in args) p.ArgumentList.Add(a);
        p.Environment["GIT_TERMINAL_PROMPT"] = "0";
        p.Environment["GCM_INTERACTIVE"] = interactive ? "Always" : "Never";
        p.Environment["GIT_EDITOR"] = "true";
        using var process = Process.Start(p) ?? throw new InvalidOperationException("Не удалось запустить Git.");
        var output = process.StandardOutput.ReadToEndAsync();
        var error = process.StandardError.ReadToEndAsync();
        using var timeout = new CancellationTokenSource(TimeSpan.FromMinutes(interactive || args[0] == "clone" ? 15 : 3));
        try { await process.WaitForExitAsync(timeout.Token); }
        catch (OperationCanceledException) { try { process.Kill(true); } catch { } throw new TimeoutException("Истекло время ожидания Git."); }
        var stdout = await output; await error;
        if (process.ExitCode != 0) throw new InvalidOperationException($"Git {args[0]}: код {process.ExitCode}. Проверь авторизацию, сеть или состояние репозитория. При необходимости используй Git вручную.");
        return stdout;
    }
    internal static Task<string> Run(Repo r, params string[] args) => Run(r.Folder, r.Account, false, args);
    internal static async Task<Repo> Inspect(Repo r)
    {
        var top = (await Run(r, "rev-parse", "--show-toplevel")).Trim();
        if (!Path.GetFullPath(top).TrimEnd('\\','/').Equals(Path.GetFullPath(r.Folder).TrimEnd('\\','/'), StringComparison.OrdinalIgnoreCase)) throw new InvalidOperationException("Выбери корень клона Git.");
        var remote = (await Run(r, "remote", "get-url", "origin")).Trim();
        if (Uri.TryCreate(remote, UriKind.Absolute, out var u) && u.UserInfo.Length > 0 && !u.UserInfo.Contains(':') && u.Host == "github.com")
            remote = new UriBuilder(u) { UserName = "", Password = "" }.Uri.AbsoluteUri;
        if (!SafeRemote(remote, out var canonical)) throw new InvalidOperationException("Поддерживается только HTTPS origin на github.com. Удали токены из URL.");
        if (r.Remote.Length > 0 && (!SafeRemote(r.Remote, out var expected) || !expected.Equals(canonical, StringComparison.OrdinalIgnoreCase))) throw new InvalidOperationException("Адрес origin не совпадает с настройками. Проверь его вручную.");
        var branch = (await Run(r, "branch", "--show-current")).Trim();
        if (branch.Length == 0) throw new InvalidOperationException("Detached HEAD: выбери ветку в Git.");
        if (r.Branch.Length > 0 && r.Branch != branch) throw new InvalidOperationException("Текущая ветка изменена. Выбери её заново в настройках.");
        await Run(r, "check-ref-format", "refs/heads/" + branch);
        return r with { Remote = canonical, Branch = branch };
    }
    internal static async Task CheckState(Repo r)
    {
        foreach (var state in new[] { "MERGE_HEAD", "CHERRY_PICK_HEAD", "REVERT_HEAD", "rebase-merge", "rebase-apply", "BISECT_LOG", "index.lock" })
        {
            var path = (await Run(r, "rev-parse", "--git-path", state)).Trim();
            if (!Path.IsPathRooted(path)) path = Path.Combine(r.Folder, path);
            if (File.Exists(path) || Directory.Exists(path)) throw new InvalidOperationException("Незавершённая операция Git: " + state);
        }
    }
    internal static async Task Fetch(Repo r) => await Run(r, "fetch", "--no-tags", "--no-recurse-submodules", AccountUrl(r), "+refs/heads/" + r.Branch + ":refs/remotes/origin/" + r.Branch);
    internal static string Tracking(Repo r) => "refs/remotes/origin/" + r.Branch;
    internal static async Task<(int Ahead,int Behind)> Divergence(Repo r)
    {
        var s = (await Run(r, "rev-list", "--left-right", "--count", "HEAD..." + Tracking(r))).Split((char[]?)null, StringSplitOptions.RemoveEmptyEntries);
        return (int.Parse(s[0]),int.Parse(s[1]));
    }
    internal static async Task<string> Status(Repo r) => await Run(r, "status", "--porcelain=v1", "-z", "--untracked-files=all", "--no-renames");
    internal static string[] Items(string raw) => raw.Split('\0', StringSplitOptions.RemoveEmptyEntries);
    static readonly Regex SecretName = new(@"(?i)(^|/)(\.env(?:\..*)?|credentials\.json|secrets\.json|id_rsa|id_ed25519|\.netrc|\.npmrc)$|\.(pem|key|pfx|p12|kdbx)$");
    static readonly Regex Generated = new(@"(?i)(^|/)(bin|obj|build|dist|\.gradle|\.build-tools|node_modules|ARK-Performance-Logs|ARK-Performance-Backups)(/|$)|\.(log|tmp|bak|swp)$");
    static readonly Regex SecretText = new(@"(?i)github_pat_[a-z0-9_]{20,}|gh[pousr]_[a-z0-9]{20,}|AKIA[A-Z0-9]{16}|-----BEGIN [A-Z ]*PRIVATE KEY-----");
    internal static void CheckPaths(IEnumerable<string> paths, bool generated)
    {
        foreach (var path in paths)
        {
            if (SecretName.IsMatch(path)) throw new InvalidOperationException("Потенциально конфиденциальный файл: " + path);
            if (generated && Generated.IsMatch(path)) throw new InvalidOperationException("Временный файл: " + path + ". Добавь его в .gitignore вручную.");
        }
    }
    internal static async Task CheckPatch(Repo r, params string[] arguments)
    {
        var patch = await Run(r, arguments);
        if (patch.Split('\n').Any(l => l.StartsWith('+') && !l.StartsWith("+++") && SecretText.IsMatch(l)))
            throw new InvalidOperationException("Обнаружен возможный секрет в изменениях. Отправка остановлена.");
    }
    internal static async Task Backup(Repo r)
    {
        var dir = Path.Combine(Store.Root, "Backups"); Directory.CreateDirectory(dir);
        var file = Path.Combine(dir, DateTime.Now.ToString("yyyyMMdd-HHmmss") + "-" + Guid.NewGuid().ToString("N") + ".bundle");
        await Run(r, "bundle", "create", file, "HEAD");
    }
}

internal sealed class RepoDialog : Form
{
    readonly TextBox folder = new() { Dock = DockStyle.Fill };
    readonly TextBox remote = new() { Dock = DockStyle.Fill };
    readonly TextBox branch = new() { Dock = DockStyle.Fill };
    readonly TextBox account = new() { Dock = DockStyle.Fill };
    readonly ComboBox mode = new() { Dock = DockStyle.Fill, DropDownStyle = ComboBoxStyle.DropDownList };
    readonly NumericUpDown interval = new() { Minimum = 15, Maximum = 3600, Value = 60, Dock = DockStyle.Left };
    internal Repo? Value { get; private set; }
    internal bool CloneRequested { get; private set; }
    internal RepoDialog(Repo? old)
    {
        Text = "TerraSync — репозиторий"; Width = 660; Height = 365; StartPosition = FormStartPosition.CenterParent; FormBorderStyle = FormBorderStyle.FixedDialog; MaximizeBox = false; MinimizeBox = false;
        var layout = new TableLayoutPanel { Dock = DockStyle.Fill, Padding = new(15), ColumnCount = 2, AutoSize = false };
        layout.ColumnStyles.Add(new(SizeType.Absolute, 170)); layout.ColumnStyles.Add(new(SizeType.Percent, 100));
        void Row(string name, Control c) { int n = layout.RowCount++; layout.RowStyles.Add(new(SizeType.Absolute, 35)); layout.Controls.Add(new Label { Text = name, AutoSize = true, Anchor = AnchorStyles.Left }, 0, n); layout.Controls.Add(c, 1, n); }
        var browse = new Button { Text = "...", Dock = DockStyle.Right, Width = 45 };
        browse.Click += (_,_) => { using var d = new FolderBrowserDialog(); if (d.ShowDialog(this) == DialogResult.OK) folder.Text = d.SelectedPath; };
        var f = new Panel { Dock = DockStyle.Fill }; f.Controls.Add(folder); f.Controls.Add(browse);
        Row("Локальная папка", f); Row("HTTPS URL (для клона)", remote); Row("Ветка (пусто = авто)", branch); Row("GitHub login", account);
        mode.Items.AddRange(new object[] { "Отправка кнопкой", "Только скачивание", "Ручная отправка", "Автоматическая двусторонняя" }); mode.SelectedIndex = 0;
        Row("Режим", mode); Row("Интервал, секунд", interval);
        if (old != null) { folder.Text = old.Folder; remote.Text = old.Remote; branch.Text = old.Branch; account.Text = old.Account; mode.SelectedIndex = (int)old.Mode; interval.Value = Math.Clamp(old.Interval, 15, 3600); }
        var buttons = new FlowLayoutPanel { Dock = DockStyle.Fill, FlowDirection = FlowDirection.RightToLeft };
        var ok = new Button { Text = "Сохранить", AutoSize = true }; var clone = new Button { Text = "Клонировать", AutoSize = true }; var cancel = new Button { Text = "Отмена", DialogResult = DialogResult.Cancel };
        buttons.Controls.Add(ok); if(old == null) buttons.Controls.Add(clone); buttons.Controls.Add(cancel);
        Row("", buttons); Controls.Add(layout);
        void Finish(bool cloning)
        {
            try
            {
                if (string.IsNullOrWhiteSpace(folder.Text)) throw new InvalidOperationException("Укажи папку.");
                var url = remote.Text.Trim();
                if (url.Length > 0 && !Git.SafeRemote(url, out url)) throw new InvalidOperationException("Укажи HTTPS URL GitHub без логина и токена.");
                if (cloning && url.Length == 0) throw new InvalidOperationException("Укажи URL для клонирования.");
                var login = account.Text.Trim();
                if (login.Length != 0 && !Regex.IsMatch(login, @"^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$")) throw new InvalidOperationException("Неверный GitHub login.");
                if (mode.SelectedIndex == (int)SyncMode.Automatic && old?.Mode != SyncMode.Automatic &&
                    MessageBox.Show(this, "Автоматический режим отправляет файлы и удаления без дополнительных вопросов после двух совпадающих проверок. Проверка секретов ограничена. Включить?", Text, MessageBoxButtons.YesNo, MessageBoxIcon.Warning) != DialogResult.Yes) return;
                Value = new(Path.GetFullPath(folder.Text.Trim()), url, branch.Text.Trim(), login, (SyncMode)mode.SelectedIndex, (int)interval.Value);
                CloneRequested = cloning; DialogResult = DialogResult.OK; Close();
            } catch (Exception e) { MessageBox.Show(this, e.Message, Text); }
        }
        ok.Click += (_,_) => Finish(false); clone.Click += (_,_) => Finish(true); CancelButton = cancel;
    }
}
internal sealed class MainWindow : Form
{
    Config config;
    readonly DataGridView list = new() { Dock = DockStyle.Fill, ReadOnly = true, AllowUserToAddRows = false, AllowUserToDeleteRows = false, MultiSelect = false, SelectionMode = DataGridViewSelectionMode.FullRowSelect, AutoSizeColumnsMode = DataGridViewAutoSizeColumnsMode.Fill, RowHeadersVisible = false };
    readonly Label status = new() { Dock = DockStyle.Bottom, Height = 32, TextAlign = ContentAlignment.MiddleLeft };
    readonly CheckBox startup = new() { Text = "Автозапуск Windows", AutoSize = true };
    readonly FlowLayoutPanel buttons = new() { Dock = DockStyle.Top, Height = 84, Padding = new(7), AutoScroll = true };
    readonly System.Windows.Forms.Timer timer = new() { Interval = 1000 };
    readonly NotifyIcon tray = new() { Icon = SystemIcons.Application, Text = "TerraSync 3.2", Visible = true };
    readonly Dictionary<string, DateTime> due = new(StringComparer.OrdinalIgnoreCase);
    readonly Dictionary<string, string> observed = new(StringComparer.OrdinalIgnoreCase);
    readonly Dictionary<string, List<(string Source, string State, string Path)>> pending = new(StringComparer.OrdinalIgnoreCase);
    readonly DataGridView changes = new() { Dock = DockStyle.Fill, ReadOnly = true, AllowUserToAddRows = false, AllowUserToDeleteRows = false, RowHeadersVisible = false, AutoSizeColumnsMode = DataGridViewAutoSizeColumnsMode.Fill, SelectionMode = DataGridViewSelectionMode.FullRowSelect };
    readonly Label changeTitle = new() { Dock = DockStyle.Top, Height = 28, Text = "Изменения до отправки", TextAlign = ContentAlignment.MiddleLeft };
    bool busy, paused, exiting;
    const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
    internal MainWindow()
    {
        try { config = Store.Load(); } catch { config = new(new()); MessageBox.Show("Не удалось прочитать настройки. Старые файлы не удалены."); }
        Text = "TerraSync 3.2"; Width = 1120; Height = 650; MinimumSize = new(760, 500);
        foreach (var name in new[] { "Папка", "Репозиторий", "Ветка", "Аккаунт", "Режим", "Статус" }) list.Columns.Add(name, name);
        Button Add(string label, Func<Task> action)
        {
            var b = new Button { Text = label, AutoSize = true, Height = 33 };
            b.Click += async (_,_) => await Locked(action);
            buttons.Controls.Add(b); return b;
        }
        Add("Добавить / клон", () => Edit(null)); Add("Изменить", () => Edit(Selected())); Add("Удалить из списка", Remove);
        Add("Войти в GitHub", Login); Add("Проверить", () => Tick(true)); Add("Применить и отправить", Send);
        Add("Пауза / продолжить", () => { paused = !paused; status.Text = paused ? "Пауза" : "Работает"; return Task.CompletedTask; });
        Add("Журнал", () => { if (File.Exists(Store.LogFile)) Process.Start(new ProcessStartInfo(Store.LogFile) { UseShellExecute = true }); return Task.CompletedTask; });
        Add("В трей", () => { Hide(); return Task.CompletedTask; });
        using (var key = Registry.CurrentUser.OpenSubKey(RunKey)) startup.Checked = key?.GetValue("TerraSync") != null;
        startup.CheckedChanged += (_,_) => {
            try { using var key = Registry.CurrentUser.CreateSubKey(RunKey); if (startup.Checked) key.SetValue("TerraSync", "\"" + Application.ExecutablePath + "\" --tray"); else key.DeleteValue("TerraSync", false); config = config with { Startup = startup.Checked }; Store.Save(config); }
            catch (Exception e) { MessageBox.Show(e.Message); }
        };
        buttons.Controls.Add(startup);
        changes.Columns.Add("Source", "Источник"); changes.Columns.Add("State", "Изменение"); changes.Columns.Add("Path", "Файл");
        changes.Columns[0].FillWeight = 22; changes.Columns[1].FillWeight = 25; changes.Columns[2].FillWeight = 85;
        var split = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 1, RowCount = 3, Padding = new(8) };
        split.RowStyles.Add(new RowStyle(SizeType.Percent, 38));
        split.RowStyles.Add(new RowStyle(SizeType.Absolute, 28));
        split.RowStyles.Add(new RowStyle(SizeType.Percent, 62));
        split.Controls.Add(list,0,0); split.Controls.Add(changeTitle,0,1); split.Controls.Add(changes,0,2);
        Controls.Add(split); Controls.Add(status); Controls.Add(buttons);
        list.SelectionChanged += (_,_) => ShowChanges();
        var menu = new ContextMenuStrip();
        menu.Items.Add("Открыть", null, (_,_) => ShowWindow());
        menu.Items.Add("Пауза / продолжить", null, (_,_) => { paused = !paused; status.Text = paused ? "Пауза" : "Работает"; });
        menu.Items.Add("Выход", null, (_,_) => { if (busy) { tray.ShowBalloonTip(2000,"TerraSync","Сначала завершится операция Git.",ToolTipIcon.Info); return; } exiting = true; Close(); });
        tray.ContextMenuStrip = menu; tray.DoubleClick += (_,_) => ShowWindow();
        timer.Tick += async (_,_) => { if (!paused && !busy) await Locked(() => Tick(false)); };
        Shown += (_,_) => { if (Environment.GetCommandLineArgs().Contains("--tray")) Hide(); timer.Start(); };
        FormClosing += (_,e) => { if (!exiting && e.CloseReason == CloseReason.UserClosing) { e.Cancel = true; Hide(); } };
        FormClosed += (_,_) => { timer.Stop(); tray.Visible = false; tray.Dispose(); };
        RefreshRows();
    }
    void ShowWindow() { Show(); WindowState = FormWindowState.Normal; Activate(); }
    Repo? Selected() => list.CurrentRow?.Tag as Repo;
    void RefreshRows()
    {
        list.Rows.Clear();
        foreach (var r in config.Repos)
        {
            var i = list.Rows.Add(r.Folder, r.Remote, r.Branch.Length == 0 ? "Авто" : r.Branch, r.Account.Length == 0 ? "Не указан" : r.Account, new[] { "Кнопкой", "Скачивание", "Ручная", "Автоматическая" }[(int)r.Mode], "Готов");
            list.Rows[i].Tag = r;
        }
        ShowChanges();
    }
    void ShowChanges()
    {
        changes.Rows.Clear();
        var r = Selected();
        if (r == null || !pending.TryGetValue(r.Folder, out var rows)) { changeTitle.Text = "Изменения — ожидается проверка"; return; }
        changeTitle.Text = $"Изменения до синхронизации: {rows.Count}";
        foreach (var item in rows)
        {
            var i = changes.Rows.Add(item.Source, item.State, item.Path);
            changes.Rows[i].Cells[1].Style.ForeColor = item.State.Contains("Удал") ? Color.Firebrick : item.State.Contains("Добав") ? Color.SeaGreen : Color.DarkOrange;
        }
    }
    static string Describe(string code) => code.Contains('?') || code.Contains('A') ? "Добавлен" : code.Contains('D') ? "Удалён" : code.Contains('M') ? "Изменён" : code;
    async Task Capture(Repo r, string raw, bool fetched)
    {
        var rows = Git.Items(raw).Select(x => ("ПК", Describe(x[..2]), x[3..])).ToList();
        if (fetched)
        {
            async Task AddDiff(string source, string range)
            {
                var fields = Git.Items(await Git.Run(r, "diff", "--name-status", "-z", "--no-renames", range));
                for (int i=0; i+1<fields.Length; i+=2) rows.Add((source, Describe(fields[i]), fields[i+1]));
            }
            await AddDiff("GitHub", "HEAD..." + Git.Tracking(r));
            await AddDiff("Коммит ПК", Git.Tracking(r) + "...HEAD");
        }
        bool changed = !pending.TryGetValue(r.Folder, out var old) || !old.SequenceEqual(rows);
        pending[r.Folder] = rows;
        if (changed && Selected()?.Folder == r.Folder) ShowChanges();
        if (changed) foreach (var item in rows) Store.Log(r.Folder + " | " + item.Item1 + " | " + item.Item2 + " | " + item.Item3);
    }
    async Task<string> Fingerprint(Repo r, string raw)
    {
        var b = new StringBuilder((await Git.Run(r,"rev-parse","HEAD")).Trim()).Append('|').Append((await Git.Run(r,"write-tree")).Trim()).Append('|').Append((await Git.Run(r,"rev-parse",Git.Tracking(r))).Trim()).Append('|').Append(raw);
        foreach (var entry in Git.Items(raw))
        {
            var path = Path.Combine(r.Folder, entry[3..]);
            if (!File.Exists(path)) continue;
            var info = new FileInfo(path);
            if (info.Length > 90L * 1024 * 1024 || (info.Attributes & FileAttributes.ReparsePoint) != 0) throw new InvalidOperationException("Файл требует ручной проверки: " + entry[3..]);
            using var stream = File.Open(path, FileMode.Open, FileAccess.Read, FileShare.Read);
            b.Append(Convert.ToHexString(await SHA256.HashDataAsync(stream)));
        }
        return Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(b.ToString())));
    }
    void Mark(Repo r, string text)
    {
        status.Text = text; Store.Log(r.Folder + " | " + text);
        foreach (DataGridViewRow row in list.Rows) if (row.Tag is Repo old && old.Folder == r.Folder) row.Cells[5].Value = text;
    }
    async Task Locked(Func<Task> action)
    {
        if (busy) return;
        busy = true; buttons.Enabled = false;
        try { await action(); } catch (Exception e) { status.Text = e.Message; Store.Log(e.Message); if (Visible) MessageBox.Show(this, e.Message, Text); else tray.ShowBalloonTip(3500, Text, e.Message, ToolTipIcon.Warning); }
        finally { busy = false; buttons.Enabled = true; }
    }
    async Task Edit(Repo? old)
    {
        using var d = new RepoDialog(old);
        if (d.ShowDialog(this) != DialogResult.OK || d.Value == null) return;
        var r = d.Value;
        if (config.Repos.Any(x => x != old && x.Folder.TrimEnd('\\').Equals(r.Folder.TrimEnd('\\'), StringComparison.OrdinalIgnoreCase))) throw new InvalidOperationException("Эта папка уже добавлена.");
        if (d.CloneRequested)
        {
            if (Directory.Exists(r.Folder) && Directory.EnumerateFileSystemEntries(r.Folder).Any()) throw new InvalidOperationException("Для клонирования выбери пустую или новую папку.");
            var parent = Path.GetDirectoryName(r.Folder) ?? throw new InvalidOperationException("Нельзя клонировать в корень диска.");
            Directory.CreateDirectory(parent);
            var args = new List<string> { "clone", "--no-recurse-submodules" };
            if (r.Branch.Length > 0) { args.Add("--branch"); args.Add(r.Branch); }
            args.Add("--"); args.Add(Git.AccountUrl(r)); args.Add(r.Folder);
            await Git.Run(parent, r.Account, true, args.ToArray());
        }
        r = await Git.Inspect(r);
        if (old != null) config.Repos.Remove(old);
        config.Repos.Add(r); Store.Save(config); RefreshRows();
    }
    Task Remove()
    {
        var r = Selected(); if (r == null) return Task.CompletedTask;
        if (MessageBox.Show(this, "Удалить только из списка? Файлы останутся на ПК.", Text, MessageBoxButtons.YesNo) == DialogResult.Yes)
        { config.Repos.Remove(r); Store.Save(config); RefreshRows(); }
        return Task.CompletedTask;
    }
    async Task Login()
    {
        var r = Selected() ?? throw new InvalidOperationException("Выбери репозиторий.");
        r = await Git.Inspect(r);
        if (r.Account.Length == 0) throw new InvalidOperationException("Укажи свой GitHub login в настройках.");
        await Git.Run(r.Folder, r.Account, true, "credential-manager", "github", "login", "--username", r.Account);
        await Git.Run(r.Folder, r.Account, true, "ls-remote", Git.AccountUrl(r), "HEAD");
        Mark(r, "Проверка доступа завершена. Учетные данные хранит GCM.");
    }
    async Task Tick(bool manual)
    {
        foreach (var configured in config.Repos.ToArray())
        {
            if (!manual && due.TryGetValue(configured.Folder, out var t) && t > DateTime.Now) continue;
            due[configured.Folder] = DateTime.Now.AddSeconds(configured.Interval);
            try
            {
                var r = await Git.Inspect(configured);
                if (configured != r) { var i = config.Repos.IndexOf(configured); config.Repos[i] = r; Store.Save(config); RefreshRows(); }
                if (r.Account.Length == 0 && r.Mode != SyncMode.Download) { Mark(r, "Укажи GitHub login"); continue; }
                await Git.CheckState(r);
                var raw = await Git.Status(r);
                await Capture(r, raw, false);
                await Git.Fetch(r);
                var (ahead, behind) = await Git.Divergence(r);
                await Capture(r, raw, true);
                if (raw.Length == 0 && ahead == 0)
                {
                    if (behind > 0) { await Git.Run(r, "merge", "--ff-only", "--no-autostash", Git.Tracking(r)); Mark(r, "Обновлено"); }
                    else Mark(r, "Синхронизировано");
                    observed.Remove(r.Folder); if (behind > 0) await Capture(r, await Git.Status(r), true); continue;
                }
                if (r.Mode == SyncMode.Download) { Mark(r, "Есть локальные изменения — скачивание приостановлено"); continue; }
                if (behind > 0) { Mark(r, "Ветка отстала: разреши изменения вручную. Авто-merge отключён."); continue; }
                if (r.Mode != SyncMode.Automatic) { Mark(r, "Есть изменения — нажми «Применить и отправить»"); continue; }
                var token = await Fingerprint(r, raw);
                if (!observed.TryGetValue(r.Folder, out var prior) || prior != token)
                {
                    observed[r.Folder] = token;
                    Mark(r, "Авто: ожидается следующая стабильная проверка");
                    continue;
                }
                await Approve(r, token);

            }
            catch (Exception e) { Mark(configured, "Пауза: " + e.Message); }
        }
    }
    async Task Send()
    {
        var r = await Git.Inspect(Selected() ?? throw new InvalidOperationException("Выбери репозиторий."));
        if (r.Mode == SyncMode.Download) throw new InvalidOperationException("Режим только скачивания.");
        await Approve(r);
    }
    async Task Approve(Repo r, string? expected = null)
    {
        if (r.Account.Length == 0) throw new InvalidOperationException("Укажи GitHub login перед отправкой.");
        await Git.CheckState(r); await Git.Fetch(r);
        var (ahead, behind) = await Git.Divergence(r);
        if (behind > 0) throw new InvalidOperationException("Ветка отстала. Разреши изменения вручную.");
        var raw = await Git.Status(r);
        if (raw.Length == 0 && ahead == 0) { Mark(r, "Синхронизировано"); return; }
        await Capture(r, raw, true);
        var snapshot = await Fingerprint(r, raw);
        if (expected != null && snapshot != expected) { observed.Remove(r.Folder); Mark(r, "Файлы изменились — новая проверка"); return; }
        var entries = Git.Items(raw);
        var paths = entries.Select(x => x[3..]).ToArray();
        Git.CheckPaths(paths, true);
        if (entries.Count(x => x[..2].Contains('D')) > 20) throw new InvalidOperationException("Более 20 удалений. Проверь и отправь вручную.");
        foreach (var path in paths)
        {
            var full = Path.Combine(r.Folder, path);
            if (File.Exists(full) && new FileInfo(full).Length > 90L * 1024 * 1024) throw new InvalidOperationException("Файл превышает 90 МБ: " + path);
        }
        if (entries.Length > 0)
        {
            await Git.Run(r, "var", "GIT_AUTHOR_IDENT");
            if (await Fingerprint(r, await Git.Status(r)) != snapshot) throw new InvalidOperationException("Файлы изменились. Повтори проверку.");
            await Git.Run(r, "add", "-A");
        }
        var staged = await Git.Run(r, "diff", "--cached", "--name-only", "-z");
        Git.CheckPaths(Git.Items(staged), true);
        var stagedDeletes = Git.Items(await Git.Run(r, "diff", "--cached", "--name-only", "--diff-filter=D", "-z"));
        if (stagedDeletes.Length > 20) throw new InvalidOperationException("Более 20 удалений. Индекс сохранён для ручной проверки.");
        await Git.CheckPatch(r, "diff", "--cached", "--no-ext-diff", "--no-textconv", "--unified=0");
        var outgoing = Git.Items(await Git.Run(r, "log", "--format=", "--name-only", "-z", Git.Tracking(r) + "..HEAD")).Select(x => x.TrimStart('\n','\r')).Where(x => x.Length > 0).ToArray();
        Git.CheckPaths(outgoing, false);
        await Git.CheckPatch(r, "log", "-p", "--no-ext-diff", "--no-textconv", "--unified=0", Git.Tracking(r) + "..HEAD");
        var tree = (await Git.Run(r, "write-tree")).Trim();
        var head = (await Git.Run(r, "rev-parse", "HEAD")).Trim();
        await Git.Inspect(r); await Git.CheckState(r);
        if ((await Git.Run(r, "write-tree")).Trim() != tree || (await Git.Run(r, "rev-parse", "HEAD")).Trim() != head) throw new InvalidOperationException("Изменения поменялись после подтверждения. Повтори проверку.");
        if (staged.Length > 0) await Git.Run(r, "commit", "-m", "TerraSync: " + DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss"));
        var toPush = (await Git.Run(r, "rev-parse", "HEAD")).Trim();
        await Git.Backup(r);
        await Git.Run(r, "push", "--no-follow-tags", "--porcelain", Git.AccountUrl(r), toPush + ":refs/heads/" + r.Branch);
        await Git.Fetch(r);
        observed.Remove(r.Folder);
        await Capture(r, await Git.Status(r), true);
        Mark(r, "Отправлено");
    }
}
internal static class Program
{
    [STAThread]
    static void Main()
    {
        ApplicationConfiguration.Initialize();
        using var mutex = new Mutex(false, @"Local\TerraIDeAutoSync");
        bool owned;
        try { owned = mutex.WaitOne(0); } catch (AbandonedMutexException) { owned = true; }
        if (!owned) { MessageBox.Show("Закрой предыдущую TerraSync через значок в трее."); return; }
        try { Application.Run(new MainWindow()); }
        finally { mutex.ReleaseMutex(); }
    }
}
