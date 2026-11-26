[CmdletBinding()]
param(
    [ValidateSet('Menu','Status','Apply','Restore')][string]$Mode = 'Menu',
    [ValidateSet('Balanced','FPS')][string]$Profile = 'Balanced',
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
if (-not $ArkRoot) { $ArkRoot = Read-Host 'Enter ARK root folder (contains ShooterGame)' }
$ArkRoot = $ArkRoot.Trim().Trim('"')
if (-not (Test-ArkRoot $ArkRoot)) { throw 'ARK Survival Evolved executable not found. Use the Steam game folder.' }
$ArkRoot = (Resolve-Path -LiteralPath $ArkRoot).Path
$ini = Join-Path $ArkRoot 'ShooterGame\Saved\Config\WindowsNoEditor\GameUserSettings.ini'
if (-not (Test-Path -LiteralPath $ini -PathType Leaf)) { throw 'Start ARK once, then close it to generate GameUserSettings.ini.' }
$backupDir = Join-Path $ArkRoot 'ARK-Performance-Backups'
$backup = Join-Path $backupDir 'GameUserSettings.original.ini'
$steamapps = Split-Path -Parent (Split-Path -Parent $ArkRoot)
$manifest = Join-Path $steamapps 'appmanifest_346110.acf'
Write-Host 'ARK Performance v0.2.0 | target Steam build 21291776 (2025-12-23)'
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
    Write-Host '0 - Exit'
    switch (Read-Host 'Select') {
        '1' { $Mode = 'Status'; $Profile = 'Balanced' }
        '2' { $Mode = 'Apply'; $Profile = 'Balanced' }
        '3' { $Mode = 'Status'; $Profile = 'FPS' }
        '4' { $Mode = 'Apply'; $Profile = 'FPS' }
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
if ($Mode -eq 'Restore') {
    if (-not (Test-Path -LiteralPath $backup -PathType Leaf)) { throw 'Original backup not found.' }
    $snapshot = New-BackupPath 'before-restore'
    $temp = "$ini.$([Guid]::NewGuid().ToString('N')).tmp"
    Copy-Item -LiteralPath $backup -Destination $temp
    Write-Config $temp $snapshot
    Write-Host "Original settings restored. Previous config: $snapshot"
    return
}
$quality = if ($Profile -eq 'FPS') { '0' } else { '1' }
$settings = @{
    'ScalabilityGroups' = @{
        'sg.ShadowQuality' = $quality
        'sg.PostProcessQuality' = $quality
        'sg.EffectsQuality' = $quality
    }
    '/Script/ShooterGame.ShooterGameUserSettings' = @{
        'bUseDistanceFieldAmbientOcclusion' = 'False'
        'bDistanceFieldShadowing' = 'False'
        'bMotionBlur' = 'False'
        'bFilmGrain' = 'False'
        'bDisableBloom' = 'True'
        'bDisableLightShafts' = 'True'
    }
}
if ($Profile -eq 'FPS') {
    $settings['ScalabilityGroups']['sg.GroundClutterQuality'] = '0'
}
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
            $new = $settings[$section][$key]
            $seen["$section|$key"] = $true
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
Write-Host "Applied. Original backup: $backup"
Write-Host "Previous config: $snapshot"
Write-Host 'Compare FPS at the same location. In-game settings may override the profile.'
