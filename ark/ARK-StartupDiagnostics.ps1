[CmdletBinding()]
param(
    [ValidateRange(30,1800)][int]$Seconds = 600,
    [ValidateRange(30,1800)][int]$WaitSeconds = 300
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$root = $PSScriptRoot
if (-not (Test-Path (Join-Path $root 'ShooterGame\Binaries\Win64\ShooterGame.exe'))) {
    $root = Split-Path -Parent $root
}
if (-not (Test-Path (Join-Path $root 'ShooterGame\Binaries\Win64\ShooterGame.exe'))) {
    $root = (Read-Host 'ARK game root (contains ShooterGame)').Trim().Trim('"')
}
$exe = Join-Path $root 'ShooterGame\Binaries\Win64\ShooterGame.exe'
if (-not (Test-Path -LiteralPath $exe -PathType Leaf)) { throw 'ARK executable not found.' }
$exe = (Resolve-Path -LiteralPath $exe).Path
$root = (Resolve-Path -LiteralPath $root).Path
$logDir = Join-Path $root 'ARK-Performance-Logs'
New-Item -ItemType Directory -Path $logDir -Force | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$csv = Join-Path $logDir "startup-$stamp.csv"
$report = Join-Path $logDir "startup-$stamp-summary.txt"
function Find-Ark {
    Get-Process -Name ShooterGame -ErrorAction SilentlyContinue | Where-Object {
        try { $_.Path -eq $exe } catch { $false }
    } | Select-Object -First 1
}
$p = Find-Ark
if (-not $p) {
    Write-Host 'Start ARK manually in Steam now. This tool never launches the game.'
    Write-Host "Waiting for ShooterGame.exe (up to $WaitSeconds seconds)..."
    $wait = [Diagnostics.Stopwatch]::StartNew()
    while (-not $p -and $wait.Elapsed.TotalSeconds -lt $WaitSeconds) {
        Start-Sleep -Milliseconds 500
        $p = Find-Ark
    }
}
if (-not $p) { throw 'ARK process not found. Run Steam normally or start ARK and rerun this tool.' }
Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
public static class ArkStartupIO {
    [StructLayout(LayoutKind.Sequential)]
    public struct Counters {
        public ulong ReadOperationCount, WriteOperationCount, OtherOperationCount;
        public ulong ReadTransferCount, WriteTransferCount, OtherTransferCount;
    }
    [DllImport("kernel32.dll", SetLastError=true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    public static extern bool GetProcessIoCounters(IntPtr handle, out Counters counters);
}
'@
$clock = [Diagnostics.Stopwatch]::StartNew()
$lastTime = 0.0
$lastCpu = $null
$lastRead = $null
$lastWrite = $null
$freezeStart = $null
$episodes = New-Object 'System.Collections.Generic.List[double]'
$peakRam = 0.0
$windowSeen = $false
$lastWindowTime = $null
$endReason = 'Monitoring limit reached'
Write-Host 'ARK startup diagnostics v0.3.1'
Write-Host "Attached to existing game process (PID $($p.Id))."
Write-Host 'For a clean comparison leave the game at the main menu during this run.'
Write-Host 'The game will remain open. This tool does not change graphics, saves or game files.'
Write-Host "Logging: $csv"
try {
    while ($clock.Elapsed.TotalSeconds -lt $Seconds) {
        $p.Refresh()
        if ($p.HasExited) { $endReason = 'Game exited'; break }
        $t = $clock.Elapsed.TotalSeconds
        $cpu = $p.TotalProcessorTime.TotalSeconds
        $dt = $t - $lastTime
        $cpuPct = if ($null -ne $lastCpu -and $dt -gt 0) { [math]::Round(100 * ($cpu-$lastCpu) / ($dt*[Environment]::ProcessorCount),1) } else { $null }
        $io = New-Object 'ArkStartupIO+Counters'
        $read = $null; $write = $null; $readRate = $null; $writeRate = $null
        try {
            if ([ArkStartupIO]::GetProcessIoCounters($p.Handle,[ref]$io)) {
                $read = $io.ReadTransferCount; $write = $io.WriteTransferCount
                if ($null -ne $lastRead -and $dt -gt 0) {
                    $readRate = [math]::Round(($read-$lastRead)/1MB/$dt,2)
                    $writeRate = [math]::Round(($write-$lastWrite)/1MB/$dt,2)
                }
            }
        } catch {}
        $ram = [math]::Round($p.WorkingSet64/1MB,1)
        $peakRam = [math]::Max($peakRam,$ram)
        $state = 'NoWindow'
        if ($p.MainWindowHandle -ne [IntPtr]::Zero) {
            $windowSeen = $true
            $lastWindowTime = $t
            if ($p.Responding) {
                $state = 'Responding'
                if ($null -ne $freezeStart) {
                    $duration = [math]::Round($t-$freezeStart,1)
                    $episodes.Add($duration)
                    Write-Host "Recovered after approximately $duration seconds."
                    $freezeStart = $null
                }
            } else {
                $state = 'NotResponding'
                if ($null -eq $freezeStart) {
                    $freezeStart = $t
                    Write-Host "Window not responding at $([math]::Round($t,1)) seconds." -ForegroundColor Yellow
                }
            }
        } elseif ($null -ne $freezeStart) {
            $freezeStart = $null
        }
        [pscustomobject]@{
            Timestamp = (Get-Date).ToString('o')
            ElapsedSec = [math]::Round($t,2)
            WindowState = $state
            CpuPercentOfTotal = $cpuPct
            WorkingSetMB = $ram
            PrivateMemoryMB = [math]::Round($p.PrivateMemorySize64/1MB,1)
            ProcessReadMBps = $readRate
            ProcessWriteMBps = $writeRate
        } | Export-Csv -LiteralPath $csv -Append -NoTypeInformation -Encoding UTF8
        $lastTime=$t; $lastCpu=$cpu; $lastRead=$read; $lastWrite=$write
        Write-Progress -Activity 'Observing ARK startup' -Status "$state | RAM $ram MB" -PercentComplete ([math]::Min(100,100*$t/$Seconds))
        Start-Sleep -Milliseconds 1000
    }
} finally {
    Write-Progress -Activity 'Observing ARK startup' -Completed
    $longest = if ($episodes.Count) { ($episodes | Measure-Object -Maximum).Maximum } else { 0 }
    $unfinished = if ($null -ne $freezeStart -and $null -ne $lastWindowTime) { [math]::Round($lastWindowTime-$freezeStart,1) } else { 0 }
    @(
        'ARK startup diagnostics v0.3.1'
        "Reason: $endReason"
        "Window detected: $windowSeen"
        "Completed unresponsive episodes: $($episodes.Count)"
        "Longest completed episode (approx seconds): $longest"
        "Unfinished episode observed seconds: $unfinished"
        "Peak working set MB: $peakRam"
        'Window response is a Windows responsiveness heuristic, not a frame-time measurement.'
        'Process I/O includes cached and non-disk I/O; it is not physical SSD throughput.'
        'No change to game configuration was made.'
        "CSV: $csv"
    ) | Set-Content -LiteralPath $report -Encoding UTF8
    Get-Content -LiteralPath $report
    Write-Host "Summary: $report"
}
