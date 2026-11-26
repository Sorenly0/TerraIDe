[CmdletBinding()]
param(
    [ValidateSet('Menu','Status','Apply','Restore','Undo')][string]$Mode = 'Menu',
    [ValidateSet('Quality','Balanced','FPS')][string]$Profile = 'Balanced',
    [string]$ArkRoot
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Test-ArkRoot([string]$Path) {
    if (-not $Path) { return $false }
    return (Test-Path -LiteralPath (Join-Path $Path 'ShooterGame\Binaries\Win64\ShooterGame.exe') -PathType Leaf)
}
if (-not $ArkRoot) {
    foreach ($candidate in @($PSScriptRoot, (Split-Path -Parent $PSScriptRoot), (Get-Location).Path)) {
        if (Test-ArkRoot $candidate) { $ArkRoot = $candidate; break }
    }
}
if (-not $ArkRoot) {
    $steamRoots = @()
    foreach ($key in @('HKCU:\Software\Valve\Steam','HKLM:\SOFTWARE\WOW6432Node\Valve\Steam','HKLM:\SOFTWARE\Valve\Steam')) {
        $entry = Get-ItemProperty -LiteralPath $key -ErrorAction SilentlyContinue
        if ($entry) {
            foreach ($name in @('SteamPath','InstallPath')) {
                $property = $entry.PSObject.Properties[$name]
                if ($property -and $property.Value -and (Test-Path -LiteralPath $property.Value -PathType Container)) {
                    $steamRoots += [string]$property.Value
                }
            }
        }
    }
    $libraries = @($steamRoots)
    foreach ($steam in @($steamRoots | Select-Object -Unique)) {
        $vdf = Join-Path $steam 'steamapps\libraryfolders.vdf'
        if (Test-Path -LiteralPath $vdf -PathType Leaf) {
            foreach ($match in [regex]::Matches((Get-Content -LiteralPath $vdf -Raw),'(?m)^\s*"path"\s+"([^"]+)"')) {
                $libraries += $match.Groups[1].Value.Replace('\\','\')
            }
        }
    }
    $found = @()
    foreach ($library in @($libraries | Select-Object -Unique)) {
        $apps = Join-Path $library 'steamapps'
        $acf = Join-Path $apps 'appmanifest_346110.acf'
        if (Test-Path -LiteralPath $acf -PathType Leaf) {
            if ((Get-Content -LiteralPath $acf -Raw) -match '(?m)^\s*"installdir"\s+"([^"]+)"') {
                $candidate = Join-Path (Join-Path $apps 'common') $Matches[1]
                if (Test-ArkRoot $candidate) { $found += (Resolve-Path -LiteralPath $candidate).Path }
            }
        }
    }
    $found = @($found | Select-Object -Unique)
    if ($found.Count -eq 1) { $ArkRoot = $found[0] }
    elseif ($found.Count -gt 1) { Write-Host 'Multiple installations detected:'; $found | ForEach-Object { Write-Host $_ } }
}
if (-not $ArkRoot) { $ArkRoot = Read-Host 'Enter ARK root folder (contains ShooterGame)' }
$ArkRoot = $ArkRoot.Trim().Trim('"')
if (-not (Test-ArkRoot $ArkRoot)) { throw 'ARK Survival Evolved executable not found. Use the Steam game folder.' }
$ArkRoot = (Resolve-Path -LiteralPath $ArkRoot).Path
$ini = Join-Path $ArkRoot 'ShooterGame\Saved\Config\WindowsNoEditor\GameUserSettings.ini'
if (-not (Test-Path -LiteralPath $ini -PathType Leaf)) { throw 'Start ARK once, then close it to generate GameUserSettings.ini.' }
$backupDir = Join-Path $ArkRoot 'ARK-Performance-Backups'
$backup = Join-Path $backupDir 'GameUserSettings.original.ini'
$latestBackup = Join-Path $backupDir 'GameUserSettings.previous.ini'
$steamapps = Split-Path -Parent (Split-Path -Parent $ArkRoot)
$manifest = Join-Path $steamapps 'appmanifest_346110.acf'
Write-Host 'ARK Performance v0.5.0 | target Steam build 21291776 (2025-12-23)'
Write-Host "Game root: $ArkRoot"
if (Test-Path -LiteralPath $manifest -PathType Leaf) {
    $manifestText = Get-Content -LiteralPath $manifest -Raw
    if ($manifestText -match '"buildid"\s+"(\d+)"') {
        $build = $Matches[1]
        Write-Host "Installed Steam build: $build"
        if ($build -ne '21291776') { Write-Warning 'Different build. Profile compatibility is not verified.' }
    }
} else { Write-Warning 'Steam build could not be detected.' }

if ($Mode -eq 'Menu') {
    Write-Host ''
    Write-Host '1 - Preview Balanced profile'
    Write-Host '2 - Apply Balanced profile'
    Write-Host '3 - Preview FPS profile'
    Write-Host '4 - Apply FPS profile'
    Write-Host '5 - Restore original settings'
    Write-Host '6 - Preview Quality profile'
    Write-Host '7 - Apply Quality profile'
    Write-Host '8 - Undo last config change'
    Write-Host '0 - Exit'
    switch (Read-Host 'Select') {
        '1' { $Mode = 'Status'; $Profile = 'Balanced' }
        '2' { $Mode = 'Apply'; $Profile = 'Balanced' }
        '3' { $Mode = 'Status'; $Profile = 'FPS' }
        '4' { $Mode = 'Apply'; $Profile = 'FPS' }
        '6' { $Mode = 'Status'; $Profile = 'Quality' }
        '7' { $Mode = 'Apply'; $Profile = 'Quality' }
        '8' { $Mode = 'Undo' }
        '5' {
            if ((Read-Host 'Restore original full config? Later settings will be backed up. Type YES') -cne 'YES') { return }
            $Mode = 'Restore'
        }
        default { return }
    }
}

if ($Mode -ne 'Status' -and (Get-Process -Name 'ShooterGame','ShooterGame_BE' -ErrorAction SilentlyContinue)) {
    throw 'Close ARK before modifying settings.'
}
function New-BackupPath([string]$Prefix) {
    return (Join-Path $backupDir ("GameUserSettings.{0}.{1}.ini" -f $Prefix, [Guid]::NewGuid().ToString('N')))
}
function Write-Config([string]$Temp, [string]$Snapshot) {
    try { [System.IO.File]::Replace($Temp, $ini, $Snapshot) }
    finally { if (Test-Path -LiteralPath $Temp) { Remove-Item -LiteralPath $Temp -Force } }
}
if ($Mode -in @('Restore','Undo')) {
    $source = if ($Mode -eq 'Undo') { $latestBackup } else { $backup }
    if (-not (Test-Path -LiteralPath $source -PathType Leaf)) { throw 'Requested backup not found.' }
    $snapshot = New-BackupPath 'before-restore'
    $temp = "$ini.$([Guid]::NewGuid().ToString('N')).tmp"
    Copy-Item -LiteralPath $source -Destination $temp
    Write-Config $temp $snapshot
    Copy-Item -LiteralPath $snapshot -Destination $latestBackup -Force
    Write-Host "Settings restored. Previous config: $snapshot"
    return
}
$caps = switch ($Profile) {
    'Quality' { @{ 'sg.ShadowQuality'=2; 'sg.PostProcessQuality'=2; 'sg.EffectsQuality'=2; 'sg.GroundClutterQuality'=2 } }
    'Balanced' { @{ 'sg.ShadowQuality'=1; 'sg.PostProcessQuality'=1; 'sg.EffectsQuality'=2; 'sg.GroundClutterQuality'=1 } }
    'FPS' { @{ 'sg.ShadowQuality'=0; 'sg.PostProcessQuality'=0; 'sg.EffectsQuality'=0; 'sg.GroundClutterQuality'=0 } }
}
$settings = @{
    'ScalabilityGroups' = $caps
    '/Script/ShooterGame.ShooterGameUserSettings' = @{
        'bUseDistanceFieldAmbientOcclusion' = 'False'
        'bDistanceFieldShadowing' = 'False'
        'bMotionBlur' = 'False'
        'bFilmGrain' = 'False'
    }
}
if ($Profile -eq 'FPS') {
    $settings['/Script/ShooterGame.ShooterGameUserSettings']['bDisableBloom'] = 'True'
    $settings['/Script/ShooterGame.ShooterGameUserSettings']['bDisableLightShafts'] = 'True'
}
Write-Host 'Resolution, resolution scale, textures, view distance, FPS limit and VSync are preserved.'
Write-Host "Profile: $Profile"
$reader = [System.IO.StreamReader]::new($ini, [System.Text.UTF8Encoding]::new($false, $true), $true)
try { $raw = $reader.ReadToEnd(); $encoding = $reader.CurrentEncoding }
finally { $reader.Dispose() }
$section = ''
$seen = @{}
$out = New-Object 'System.Collections.Generic.List[string]'
foreach ($part in [regex]::Split($raw, '(\r\n|\n|\r)')) {
    if ($part -match '^\s*\[([^\]]+)\]\s*$') {
        $section = $Matches[1]
    } elseif ($settings.ContainsKey($section) -and $part -match '^(\s*)([^;#=]+?)\s*=\s*(.*)$') {
        $key = $Matches[2].Trim()
        $old = $Matches[3]
        $indent = $Matches[1]
        if ($settings[$section].ContainsKey($key)) {
            $new = [string]$settings[$section][$key]
            $seen["$section|$key"] = $true
            if ($section -eq 'ScalabilityGroups') {
                $current = 0
                if (-not [int]::TryParse($old.Trim(),[ref]$current) -or $current -lt 0) {
                    Write-Host "$key : unsupported value (skipped)"
                    $out.Add($part)
                    continue
                }
                $new = [string][math]::Min($current,[int]$new)
            }
            Write-Host "$key : $old -> $new"
            if ($old.Trim() -cne $new) { $out.Add("$indent$key=$new"); continue }
        }
    }
    $out.Add($part)
}
foreach ($s in $settings.Keys) {
    foreach ($k in $settings[$s].Keys) {
        if (-not $seen.ContainsKey("$s|$k")) { Write-Host "$k : not present (skipped)" }
    }
}
if ($Mode -eq 'Status') { Write-Host 'Preview only. No files changed.'; return }
$updated = [string]::Join('', $out.ToArray())
if ($updated -ceq $raw) { Write-Host 'No changes needed.'; return }
New-Item -ItemType Directory -Path $backupDir -Force | Out-Null
if (-not (Test-Path -LiteralPath $backup)) { Copy-Item -LiteralPath $ini -Destination $backup }
$temp = "$ini.$([Guid]::NewGuid().ToString('N')).tmp"
$snapshot = New-BackupPath 'before-apply'
[System.IO.File]::WriteAllText($temp, $updated, $encoding)
Write-Config $temp $snapshot
Copy-Item -LiteralPath $snapshot -Destination $latestBackup -Force
Write-Host "Applied. Original backup: $backup"
Write-Host "Previous config: $snapshot"
Write-Host 'Compare FPS at the same location. In-game settings may override the profile.'
Write-Host 'For diagnosis, open the in-game console and use stat fps and stat unit if available.'
