[CmdletBinding()]
param(
    [ValidateRange(30,1800)][int]$Seconds = 180,
    [ValidateRange(30,1800)][int]$WaitSeconds = 300,
    [string]$ArkRoot
)
$ErrorActionPreference = 'Stop'
$version = '0.3.3'
$stamp = (Get-Date -Format 'yyyyMMdd-HHmmss') + "-$PID"
$fallback = Join-Path $env:LOCALAPPDATA 'ARK-Performance-Logs'
New-Item -ItemType Directory -Path $fallback -Force | Out-Null
$journal = Join-Path $fallback "startup-$stamp-status.txt"
function Log([string]$Message) {
    $line = "$(Get-Date -Format 'HH:mm:ss') $Message"
    Add-Content -LiteralPath $journal -Value $line -Encoding UTF8
    Write-Host $line
}
Log "ARK Startup Diagnostics v$version"
Log "Initial status log: $journal"
try {
    if (-not $ArkRoot) {
        foreach ($candidate in @($PSScriptRoot, (Split-Path -Parent $PSScriptRoot))) {
            if (Test-Path -LiteralPath (Join-Path $candidate 'ShooterGame\Binaries\Win64\ShooterGame.exe') -PathType Leaf) {
                $ArkRoot = $candidate
                break
            }
        }
    }
    if (-not $ArkRoot) {
        foreach ($running in @(Get-Process -Name ShooterGame -ErrorAction SilentlyContinue)) {
            try {
                if ($running.Path -and (Split-Path -Leaf $running.Path) -eq 'ShooterGame.exe') {
                    $candidate = Split-Path -Parent (Split-Path -Parent (Split-Path -Parent (Split-Path -Parent $running.Path)))
                    if (Test-Path -LiteralPath (Join-Path $candidate 'ShooterGame\Binaries\Win64\ShooterGame.exe') -PathType Leaf) {
                        $ArkRoot = $candidate
                        Log "Detected game folder from running process: $ArkRoot"
                        break
                    }
                }
            } catch {}
        }
    }
    if (-not $ArkRoot) {
        $steamRoots = @()
        foreach ($key in @('HKCU:\Software\Valve\Steam','HKLM:\SOFTWARE\WOW6432Node\Valve\Steam','HKLM:\SOFTWARE\Valve\Steam')) {
            $entry = Get-ItemProperty -LiteralPath $key -ErrorAction SilentlyContinue
            if ($entry) {
                foreach ($value in @($entry.SteamPath, $entry.InstallPath)) {
                    if ($value -and (Test-Path -LiteralPath $value -PathType Container)) { $steamRoots += $value }
                }
            }
        }
        $libraries = @($steamRoots)
        foreach ($steam in @($steamRoots | Select-Object -Unique)) {
            $vdf = Join-Path $steam 'steamapps\libraryfolders.vdf'
            if (Test-Path -LiteralPath $vdf -PathType Leaf) {
                try {
                    $raw = Get-Content -LiteralPath $vdf -Raw
                    foreach ($match in [regex]::Matches($raw, '(?m)^\s*"path"\s+"([^"]+)"')) {
                        $libraries += $match.Groups[1].Value.Replace('\\','\')
                    }
                } catch { Log "Could not read Steam library list: $($_.Exception.Message)" }
            }
        }
        $found = @()
        foreach ($library in @($libraries | Select-Object -Unique)) {
            try {
                $apps = Join-Path $library 'steamapps'
                $manifest = Join-Path $apps 'appmanifest_346110.acf'
                if (-not (Test-Path -LiteralPath $manifest -PathType Leaf)) { continue }
                $raw = Get-Content -LiteralPath $manifest -Raw
                if ($raw -match '(?m)^\s*"installdir"\s+"([^"]+)"') {
                    $candidate = Join-Path (Join-Path $apps 'common') $Matches[1]
                    if (Test-Path -LiteralPath (Join-Path $candidate 'ShooterGame\Binaries\Win64\ShooterGame.exe') -PathType Leaf) {
                        $found += (Resolve-Path -LiteralPath $candidate).Path
                    }
                }
            } catch { Log "Could not inspect Steam library: $($_.Exception.Message)" }
        }
        $found = @($found | Select-Object -Unique)
        if ($found.Count -eq 1) {
            $ArkRoot = $found[0]
            Log "Detected game folder from Steam: $ArkRoot"
        } elseif ($found.Count -gt 1) {
            Log 'Multiple ARK installations detected. Select the correct folder manually.'
            foreach ($candidate in $found) { Log $candidate }
        }
    }
    if (-not $ArkRoot) { $ArkRoot = Read-Host 'ARK game root (contains ShooterGame)' }
    $ArkRoot = $ArkRoot.Trim().Trim('"')
    $exe = Join-Path $ArkRoot 'ShooterGame\Binaries\Win64\ShooterGame.exe'
    if (-not (Test-Path -LiteralPath $exe -PathType Leaf)) { throw 'ShooterGame.exe not found. Check the Steam game folder.' }
    $exe = (Resolve-Path -LiteralPath $exe).Path
    $ArkRoot = (Resolve-Path -LiteralPath $ArkRoot).Path
    $logDir = Join-Path $ArkRoot 'ARK-Performance-Logs'
    try {
        New-Item -ItemType Directory -Path $logDir -Force | Out-Null
        $newJournal = Join-Path $logDir "startup-$stamp-status.txt"
        Copy-Item -LiteralPath $journal -Destination $newJournal
        $journal = $newJournal
    } catch {
        $logDir = $fallback
        Log "Cannot write to game folder; using $fallback"
    }
    $csv = Join-Path $logDir "startup-$stamp.csv"
    $report = Join-Path $logDir "startup-$stamp-summary.txt"
    'Timestamp,ElapsedSec,PID,WindowState,CpuPercentOfTotal,WorkingSetMB,PrivateMemoryMB,ProcessReadMBps,ProcessWriteMBps,SampleError' | Set-Content -LiteralPath $csv -Encoding UTF8
    Log "Results folder: $logDir"
    Log "CSV: $csv"
    function Find-Ark {
        $unknown = @()
        $all = @(Get-Process -Name ShooterGame -ErrorAction SilentlyContinue)
        foreach ($candidate in $all) {
            $candidatePath = $null
            try { $candidatePath = $candidate.Path } catch {}
            if ($candidatePath -eq $exe) { return $candidate }
            if (-not $candidatePath) { $unknown += $candidate }
        }
        if ($all.Count -eq 1 -and $unknown.Count -eq 1) {
            return $unknown[0]
        }
        return $null
    }
    Log 'Start ARK manually via Steam. This tool never launches the game.'
    $wait = [Diagnostics.Stopwatch]::StartNew()
    $p = Find-Ark
    while (-not $p -and $wait.Elapsed.TotalSeconds -lt $WaitSeconds) {
        Start-Sleep -Milliseconds 500
        $p = Find-Ark
    }
    if (-not $p) { throw 'No matching ShooterGame process found within the wait period.' }
    Log "Attached PID $($p.Id). Monitoring for $Seconds seconds."
    $ioAvailable = $false
    try {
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
        $ioAvailable = $true
    } catch { Log "Optional I/O monitoring unavailable: $($_.Exception.Message)" }
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $lastTime = 0.0
    $lastCpu = $null
    $lastRead = $null
    $lastWrite = $null
    $freezeStart = $null
    $episodes = New-Object 'System.Collections.Generic.List[double]'
    $peakRam = 0.0
    $samples = 0
    $errors = 0
    $reason = 'Monitoring limit reached'
    try {
        while ($clock.Elapsed.TotalSeconds -lt $Seconds) {
            $t = $clock.Elapsed.TotalSeconds
            $dt = $t - $lastTime
            $state = 'Unknown'
            $cpu = $null; $cpuPct = $null; $ram = $null; $private = $null
            $read = $null; $write = $null; $readRate = $null; $writeRate = $null
            $sampleErrors = @()
            try {
                $p.Refresh()
                if ($p.HasExited) { $reason = 'Game exited'; break }
            } catch { $sampleErrors += $_.Exception.Message }
            try {
                $cpu = $p.TotalProcessorTime.TotalSeconds
                if ($null -ne $lastCpu -and $dt -gt 0) {
                    $cpuPct = [math]::Round(100 * ($cpu-$lastCpu) / ($dt*[Environment]::ProcessorCount),1)
                }
            } catch { $sampleErrors += "CPU: $($_.Exception.Message)" }
            try {
                $ram = [math]::Round($p.WorkingSet64/1MB,1)
                $private = [math]::Round($p.PrivateMemorySize64/1MB,1)
                $peakRam = [math]::Max($peakRam,$ram)
            } catch { $sampleErrors += "RAM: $($_.Exception.Message)" }
            if ($ioAvailable) {
                try {
                    $io = New-Object 'ArkStartupIO+Counters'
                    if ([ArkStartupIO]::GetProcessIoCounters($p.Handle,[ref]$io)) {
                        $read = $io.ReadTransferCount; $write = $io.WriteTransferCount
                        if ($null -ne $lastRead -and $dt -gt 0) {
                            $readRate = [math]::Round(([double]$read-[double]$lastRead)/1MB/$dt,2)
                            $writeRate = [math]::Round(([double]$write-[double]$lastWrite)/1MB/$dt,2)
                        }
                    }
                } catch { $sampleErrors += "IO: $($_.Exception.Message)" }
            }
            try {
                if ($p.MainWindowHandle -eq [IntPtr]::Zero) { $state = 'NoWindow' }
                elseif ($p.Responding) { $state = 'Responding' }
                else { $state = 'NotResponding' }
            } catch { $sampleErrors += "Window: $($_.Exception.Message)" }
            if ($state -eq 'NotResponding' -and $null -eq $freezeStart) {
                $freezeStart = $t
                Log "Window not responding at $([math]::Round($t,1)) s"
            } elseif ($state -eq 'Responding' -and $null -ne $freezeStart) {
                $duration = [math]::Round($t-$freezeStart,1)
                $episodes.Add($duration)
                Log "Window recovered after approximately $duration s"
                $freezeStart = $null
            } elseif ($state -eq 'NoWindow' -or $state -eq 'Unknown') { $freezeStart = $null }
            if ($sampleErrors.Count -gt 0) {
                $errors++
                if ($errors -eq 1) { Log "First sample error: $($sampleErrors -join '; ')" }
            }
            [pscustomobject]@{
                Timestamp = (Get-Date).ToString('o')
                ElapsedSec = [math]::Round($t,2)
                PID = $p.Id
                WindowState = $state
                CpuPercentOfTotal = $cpuPct
                WorkingSetMB = $ram
                PrivateMemoryMB = $private
                ProcessReadMBps = $readRate
                ProcessWriteMBps = $writeRate
                SampleError = $sampleErrors -join '; '
            } | Export-Csv -LiteralPath $csv -Append -NoTypeInformation -Encoding UTF8
            $samples++
            $lastTime=$t; $lastCpu=$cpu; $lastRead=$read; $lastWrite=$write
            if ($samples -eq 1 -or $samples % 15 -eq 0) { Log "Samples: $samples | Window: $state | RAM MB: $ram" }
            Start-Sleep -Milliseconds 1000
        }
    } finally {
        $longest = if ($episodes.Count) { ($episodes | Measure-Object -Maximum).Maximum } else { 0 }
        @(
            "ARK Startup Diagnostics v$version"
            "Reason: $reason"
            "Samples: $samples"
            "Samples with errors: $errors"
            "Completed unresponsive episodes: $($episodes.Count)"
            "Longest completed episode (approx seconds): $longest"
            "Peak working set MB: $peakRam"
            'Windows responsiveness is not a direct measurement of rendering freezes.'
            'Process I/O is not physical disk throughput.'
            "CSV: $csv"
            "Status: $journal"
        ) | Set-Content -LiteralPath $report -Encoding UTF8
        Log "Summary: $report"
        Get-Content -LiteralPath $report
    }
} catch {
    Log "ERROR: $($_.Exception.Message)"
    Log "$($_.ScriptStackTrace)"
    exit 1
}
