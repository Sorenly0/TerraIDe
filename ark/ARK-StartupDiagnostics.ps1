[CmdletBinding()]
param(
    [ValidateRange(30,1800)][int]$Seconds = 180,
    [ValidateRange(30,1800)][int]$WaitSeconds = 300,
    [string]$ArkRoot,
    [ValidateSet("Baseline","FastCache","OverlayOff")][string]$Test = "Baseline",
    [switch]$Menu
)
$ErrorActionPreference = 'Stop'
$version = '0.4.0'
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
    if ($Menu) {
        Write-Host '1 - Baseline (normal Steam launch)'
        Write-Host '2 - FastCache (experimental Steam launch option -usecache)'
        Write-Host '3 - OverlayOff (disable Steam overlay for ARK)'
        switch (Read-Host 'Select [1]') {
            '2' { $Test = 'FastCache' }
            '3' { $Test = 'OverlayOff' }
            default { $Test = 'Baseline' }
        }
    }
    Log "Test profile: $Test"
    if ($Test -eq 'FastCache') {
        Log 'Close ARK. In Steam > ARK > Properties > General > Launch Options, append -usecache. Remove it after the test. Do not change other options.'
    } elseif ($Test -eq 'OverlayOff') {
        Log 'Close ARK. In Steam > ARK > Properties > General, disable Steam Overlay for this game. Restore it after the test.'
    } else {
        Log 'Launch normally with your usual graphics settings; do not add -usecache.'
    }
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
    $markerPath = Join-Path $logDir "startup-$stamp-markers.txt"
    $hardwarePath = Join-Path $logDir "startup-$stamp-system.txt"
    @("Profile: $Test", "Version: $version", "Target build: 21291776") | Set-Content -LiteralPath $hardwarePath -Encoding UTF8
    $manifest = Join-Path (Split-Path -Parent (Split-Path -Parent $ArkRoot)) 'appmanifest_346110.acf'
    if (Test-Path -LiteralPath $manifest) {
        $manifestText = Get-Content -LiteralPath $manifest -Raw
        if ($manifestText -match '"buildid"\s+"(\d+)"') {
            Add-Content -LiteralPath $hardwarePath -Value "Installed build: $($Matches[1])" -Encoding UTF8
            if ($Matches[1] -ne '21291776') { Log 'Warning: installed build differs from target.' }
        }
    }
    try {
        $cpuInfo = @(Get-CimInstance Win32_Processor -OperationTimeoutSec 5 | Select-Object Name,NumberOfCores,NumberOfLogicalProcessors)
        $os = Get-CimInstance Win32_OperatingSystem -OperationTimeoutSec 5
        $gpu = @(Get-CimInstance Win32_VideoController -OperationTimeoutSec 5 | Select-Object Name,DriverVersion)
        @($cpuInfo | ForEach-Object {"CPU: $($_.Name) | cores: $($_.NumberOfCores) | threads: $($_.NumberOfLogicalProcessors)"}) | Add-Content -LiteralPath $hardwarePath -Encoding UTF8
        Add-Content -LiteralPath $hardwarePath -Value "RAM MiB: $([math]::Round($os.TotalVisibleMemorySize/1024))" -Encoding UTF8
        @($gpu | ForEach-Object {"GPU: $($_.Name) | driver: $($_.DriverVersion)"}) | Add-Content -LiteralPath $hardwarePath -Encoding UTF8
    } catch { Log "System inventory unavailable: $($_.Exception.Message)" }
    'Hold F8 for one second while ARK is foreground to mark a visible freeze. One marker per key press.' | Set-Content -LiteralPath $markerPath -Encoding UTF8
    'Timestamp,ElapsedSec,PID,WindowState,CpuPercentOfTotal,WorkingSetMB,PrivateMemoryMB,ProcessReadMBps,ProcessWriteMBps,SystemAvailableMB,ManualFreezeMarker,SampleError' | Set-Content -LiteralPath $csv -Encoding UTF8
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
    Log "Hold F8 for one second when the game visibly freezes. Results: $logDir"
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
    [StructLayout(LayoutKind.Sequential)]
    public struct MemoryStatus {
        public uint Length, Load;
        public ulong TotalPhysical, AvailablePhysical, TotalPageFile, AvailablePageFile, TotalVirtual, AvailableVirtual, AvailableExtendedVirtual;
    }
    [DllImport("kernel32.dll", SetLastError=true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    public static extern bool GlobalMemoryStatusEx(ref MemoryStatus status);
    [DllImport("user32.dll")]
    public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")]
    public static extern uint GetWindowThreadProcessId(IntPtr hwnd, out uint pid);
    [DllImport("user32.dll")]
    public static extern short GetAsyncKeyState(int key);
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
    $keyWasDown = $false
    $markerCount = 0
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
            $available = $null
            $marked = $false
            if ($ioAvailable) {
                try {
                    $mem = New-Object 'ArkStartupIO+MemoryStatus'
                    $mem.Length = [uint32][Runtime.InteropServices.Marshal]::SizeOf($mem)
                    if ([ArkStartupIO]::GlobalMemoryStatusEx([ref]$mem)) { $available = [math]::Round($mem.AvailablePhysical/1MB,1) }
                    [uint32]$foregroundPid = 0
                    [void][ArkStartupIO]::GetWindowThreadProcessId([ArkStartupIO]::GetForegroundWindow(),[ref]$foregroundPid)
                    if ($foregroundPid -eq $p.Id) {
                        $down = ([ArkStartupIO]::GetAsyncKeyState(0x77) -band 0x8000) -ne 0
                        if ($down -and -not $keyWasDown) {
                            $marked = $true
                            $markerCount++
                            Add-Content -LiteralPath $markerPath -Value ("{0:o} | elapsed {1:F2} s | visible freeze marker" -f (Get-Date),$t) -Encoding UTF8
                            Log "Manual freeze marker $markerCount at $([math]::Round($t,1)) seconds."
                        }
                        $keyWasDown = $down
                    } else { $keyWasDown = $false }
                } catch { $sampleErrors += "Marker/Memory: $($_.Exception.Message)" }
            }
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
                SystemAvailableMB = $available
                ManualFreezeMarker = $marked
                SampleError = $sampleErrors -join '; '
            } | Export-Csv -LiteralPath $csv -Append -NoTypeInformation -Encoding UTF8
            $samples++
            $lastTime=$t; $lastCpu=$cpu; $lastRead=$read; $lastWrite=$write
            if ($samples -eq 1 -or $samples % 15 -eq 0) { Log "Samples: $samples | Window: $state | RAM MB: $ram" }
            Start-Sleep -Milliseconds 500
        }
    } finally {
        $longest = if ($episodes.Count) { ($episodes | Measure-Object -Maximum).Maximum } else { 0 }
        @(
            "ARK Startup Diagnostics v$version"
            "Reason: $reason"
            "Profile: $Test"
            "Manual freeze markers: $markerCount"
            "Samples: $samples"
            "Samples with errors: $errors"
            "Completed unresponsive episodes: $($episodes.Count)"
            "Longest completed episode (approx seconds): $longest"
            "Peak working set MB: $peakRam"
            'Windows responsiveness is not a direct measurement of rendering freezes.'
            'Process I/O is not physical disk throughput.'
            "CSV: $csv"
            "Status: $journal"
            "Markers: $markerPath"
            "System: $hardwarePath"
        ) | Set-Content -LiteralPath $report -Encoding UTF8
        Log "Summary: $report"
        Get-Content -LiteralPath $report
        if ($Test -eq 'FastCache') { Log 'Remove -usecache from Steam launch options after this experimental test.' }
        if ($Test -eq 'OverlayOff') { Log 'Restore the Steam Overlay setting after the test if desired.' }
    }
} catch {
    Log "ERROR: $($_.Exception.Message)"
    Log "$($_.ScriptStackTrace)"
    exit 1
}
