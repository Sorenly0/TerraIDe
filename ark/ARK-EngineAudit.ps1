[CmdletBinding()]
param([string]$ArkRoot)
$ErrorActionPreference = 'Stop'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$out = Join-Path $env:LOCALAPPDATA "ARK-Performance-Logs\audit-$stamp-$PID"
New-Item -ItemType Directory -Path $out -Force | Out-Null
$report = Join-Path $out 'audit.txt'
function Log([string]$Message) {
    Add-Content -LiteralPath $report -Value $Message -Encoding UTF8
    Write-Host $Message
}
function TestRoot([string]$Path) {
    return ($Path -and (Test-Path -LiteralPath (Join-Path $Path 'ShooterGame\Binaries\Win64\ShooterGame.exe') -PathType Leaf))
}
function Relative([string]$Path) { return $Path.Substring($ArkRoot.Length).TrimStart('\','/') }
function Walk([string]$Root) {
    if (-not (Test-Path -LiteralPath $Root -PathType Container)) { return }
    $stack = New-Object 'System.Collections.Generic.Stack[string]'
    $stack.Push($Root)
    while ($stack.Count) {
        foreach ($item in @(Get-ChildItem -LiteralPath ($stack.Pop()) -Force -ErrorAction SilentlyContinue)) {
            if ($item.Attributes -band [IO.FileAttributes]::ReparsePoint) { continue }
            if ($item.PSIsContainer) { $stack.Push($item.FullName) } else { $item }
        }
    }
}
try {
    Log 'ARK Engine Audit v0.6.0 (read-only)'
    if (-not $ArkRoot) {
        $roots = @($PSScriptRoot,(Split-Path -Parent $PSScriptRoot))
        foreach ($p in @(Get-Process ShooterGame -ErrorAction SilentlyContinue)) {
            try { if ($p.Path) { $roots += Split-Path -Parent (Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $p.Path))) } } catch {}
        }
        $steam = @()
        foreach ($key in @('HKCU:\Software\Valve\Steam','HKLM:\SOFTWARE\WOW6432Node\Valve\Steam','HKLM:\SOFTWARE\Valve\Steam')) {
            $entry = Get-ItemProperty -LiteralPath $key -ErrorAction SilentlyContinue
            if ($entry) { foreach ($value in @($entry.SteamPath,$entry.InstallPath)) { if ($value) { $steam += $value } } }
        }
        $libraries = @($steam)
        foreach ($dir in @($steam | Select-Object -Unique)) {
            $vdf = Join-Path $dir 'steamapps\libraryfolders.vdf'
            if (Test-Path -LiteralPath $vdf) {
                foreach ($m in [regex]::Matches((Get-Content -LiteralPath $vdf -Raw),'(?m)^\s*"path"\s+"([^"]+)"')) { $libraries += $m.Groups[1].Value.Replace('\\','\') }
            }
        }
        foreach ($dir in @($libraries | Select-Object -Unique)) {
            $apps = Join-Path $dir 'steamapps'
            $acf = Join-Path $apps 'appmanifest_346110.acf'
            if ((Test-Path -LiteralPath $acf) -and ((Get-Content -LiteralPath $acf -Raw) -match '(?m)^\s*"installdir"\s+"([^"]+)"')) {
                $roots += Join-Path (Join-Path $apps 'common') $Matches[1]
            }
        }
        $valid = @($roots | Where-Object { TestRoot $_ } | ForEach-Object { (Resolve-Path -LiteralPath $_).Path } | Select-Object -Unique)
        if ($valid.Count -eq 1) { $ArkRoot = $valid[0] }
        elseif ($valid.Count -gt 1) { $valid | ForEach-Object { Write-Host $_ } }
    }
    if (-not $ArkRoot) { $ArkRoot = Read-Host 'ARK root (contains ShooterGame)' }
    $ArkRoot = $ArkRoot.Trim().Trim('"')
    if (-not (TestRoot $ArkRoot)) { throw 'ShooterGame.exe not found.' }
    $ArkRoot = (Resolve-Path -LiteralPath $ArkRoot).Path.TrimEnd('\','/')
    Log "Game folder: $ArkRoot"
    $acf = Join-Path (Split-Path -Parent (Split-Path -Parent $ArkRoot)) 'appmanifest_346110.acf'
    if ((Test-Path -LiteralPath $acf) -and ((Get-Content -LiteralPath $acf -Raw) -match '"buildid"\s+"(\d+)"')) { Log "Steam build: $($Matches[1])" }
    Log 'Inventory of engine and game content. No file content is uploaded.'
    $files = @(
        foreach ($dir in @('Engine\Binaries','Engine\Config','Engine\Content','ShooterGame\Binaries','ShooterGame\Config','ShooterGame\Content','ShooterGame\Saved\Config')) {
            Log "Scanning: $dir"
            foreach ($file in (Walk (Join-Path $ArkRoot $dir))) {
                [pscustomobject]@{ Path = (Relative $file.FullName); Extension = $file.Extension.ToLowerInvariant(); Bytes = $file.Length }
            }
        }
    )
    $files | Export-Csv -LiteralPath (Join-Path $out 'inventory.csv') -Encoding UTF8 -NoTypeInformation
    foreach ($group in ($files | Group-Object Extension | Sort-Object Count -Descending)) {
        $size = ($group.Group | Measure-Object Bytes -Sum).Sum
        Log ("{0}: {1} files, {2:N2} MiB" -f $group.Name,$group.Count,($size/1MB))
    }
    $files | Where-Object { $_.Path -match '(?i)PrimalGameData|ShaderCache|DerivedDataCache|PipelineCache|AssetRegistry|Startup|MainMenu' } |
        Export-Csv -LiteralPath (Join-Path $out 'candidates.csv') -Encoding UTF8 -NoTypeInformation
    $files | Where-Object { $_.Extension -in @('.exe','.dll') } | ForEach-Object {
        $file = Get-Item -LiteralPath (Join-Path $ArkRoot $_.Path)
        [pscustomobject]@{ Path=$_.Path; Bytes=$_.Bytes; FileVersion=$file.VersionInfo.FileVersion; ProductVersion=$file.VersionInfo.ProductVersion }
    } | Export-Csv -LiteralPath (Join-Path $out 'modules.csv') -Encoding UTF8 -NoTypeInformation
    $iniOutput = Join-Path $out 'engine-settings.txt'
    'Selected engine-related numeric settings only.' | Set-Content -LiteralPath $iniOutput -Encoding UTF8
    foreach ($item in ($files | Where-Object { $_.Extension -eq '.ini' -and $_.Path -match '(?i)(Engine|Scalability|DeviceProfiles|GameUserSettings|ConsoleVariables)\.ini$' })) {
        Add-Content -LiteralPath $iniOutput -Value ("["+$item.Path+"]") -Encoding UTF8
        $section = ''
        foreach ($line in (Get-Content -LiteralPath (Join-Path $ArkRoot $item.Path))) {
            if ($line -match '^\s*\[[^\]]+\]\s*$') { $section = $line }
            elseif ($line -match '^\s*[+.-]?(?:r\.(?:Streaming|TextureStreaming|Shader|RHICmd|Async|GTSync|OneFrameThreadLag|RenderTargetPool)|s\.|gc\.|t\.|D3D11\.|bUseAsync|bEnableAsync|PoolSize|MinDesiredFrameRate|MaxObjectsNotConsideredByGC|SizeOfPermanentObjectPool|TimeBetweenPurgingPendingKillObjects|AsyncLoading|LevelStreaming)[A-Za-z0-9_.]*\s*=\s*(?:[-+0-9.eE]+|True|False)\s*$') {
                Add-Content -LiteralPath $iniOutput -Value "$section $line" -Encoding UTF8
            }
        }
    }
    $logOut = Join-Path $out 'loading-events.txt'
    'Filtered recent log lines. Review before sharing; paths or player identifiers may appear.' | Set-Content -LiteralPath $logOut -Encoding UTF8
    $logDir = Join-Path $ArkRoot 'ShooterGame\Saved\Logs'
    foreach ($file in @(Get-ChildItem -LiteralPath $logDir -Filter '*.log' -File -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 3)) {
        Add-Content -LiteralPath $logOut -Value ("["+$file.Name+"]") -Encoding UTF8
        Get-Content -LiteralPath $file.FullName -Tail 15000 | Where-Object { $_ -match '(?i)PrimalGameData|LogStreaming|LogShader|LogD3D11RHI|LogMemory|LogGarbage|AsyncLoading|hitch|stall|LogLoad|LogPakFile|texture pool' } | Select-Object -Last 1500 | Add-Content -LiteralPath $logOut -Encoding UTF8
    }
    Log "Audit complete: $out"
    Log 'No game files, saves, settings or launch options were changed.'
    Log 'Share audit.txt, candidates.csv, modules.csv, engine-settings.txt and reviewed loading-events.txt first. inventory.csv is optional.'
} catch { Log "ERROR: $($_.Exception.Message)"; exit 1 }
