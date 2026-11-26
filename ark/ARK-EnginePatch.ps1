[CmdletBinding()]
param(
    [ValidateSet('Menu','Preview','Apply','Restore','Status')][string]$Mode='Menu',
    [ValidateSet('Streaming','Priority')][string]$Experiment='Streaming',
    [string]$ArkRoot
)
$ErrorActionPreference='Stop'
Set-StrictMode -Version Latest
$version='0.7.0'
$stamp=(Get-Date -Format 'yyyyMMdd-HHmmss')+'-'+[Guid]::NewGuid().ToString('N').Substring(0,8)
$logDir=Join-Path $env:LOCALAPPDATA 'ARK-Performance-Logs'
New-Item -ItemType Directory -Path $logDir -Force | Out-Null
$log=Join-Path $logDir "engine-patch-$stamp.txt"
function Log([string]$Message) { Add-Content -LiteralPath $log -Value $Message -Encoding UTF8; Write-Host $Message }
function TestRoot([string]$Path) { return ($Path -and (Test-Path -LiteralPath (Join-Path $Path 'ShooterGame\Binaries\Win64\ShooterGame.exe') -PathType Leaf)) }
function Resolve-Ark {
    $roots=@($PSScriptRoot,(Split-Path -Parent $PSScriptRoot),(Get-Location).Path)
    $steam=@()
    foreach($key in @('HKCU:\Software\Valve\Steam','HKLM:\SOFTWARE\WOW6432Node\Valve\Steam','HKLM:\SOFTWARE\Valve\Steam')) {
        $entry=Get-ItemProperty -LiteralPath $key -ErrorAction SilentlyContinue
        if($entry) { foreach($name in @('SteamPath','InstallPath')) {
            $prop=$entry.PSObject.Properties[$name]
            if($prop -and $prop.Value) { $steam += [string]$prop.Value }
        }}
    }
    $libraries=@($steam)
    foreach($dir in @($steam | Select-Object -Unique)) {
        $vdf=Join-Path $dir 'steamapps\libraryfolders.vdf'
        if(Test-Path -LiteralPath $vdf -PathType Leaf) {
            foreach($m in [regex]::Matches((Get-Content -LiteralPath $vdf -Raw),'(?m)^\s*"path"\s+"([^"]+)"')) { $libraries += $m.Groups[1].Value.Replace('\\','\') }
        }
    }
    foreach($dir in @($libraries | Select-Object -Unique)) {
        $apps=Join-Path $dir 'steamapps'
        $acf=Join-Path $apps 'appmanifest_346110.acf'
        if((Test-Path -LiteralPath $acf -PathType Leaf) -and ((Get-Content -LiteralPath $acf -Raw) -match '(?m)^\s*"installdir"\s+"([^"]+)"')) { $roots += Join-Path (Join-Path $apps 'common') $Matches[1] }
    }
    $found=@($roots | Where-Object {TestRoot $_} | ForEach-Object {(Resolve-Path -LiteralPath $_).Path} | Select-Object -Unique)
    if($found.Count -eq 1) { return $found[0] }
    if($found.Count -gt 1) { $found | ForEach-Object {Write-Host $_} }
    return (Read-Host 'ARK root folder (contains ShooterGame)')
}
function EnsureClosed {
    if(Get-Process -Name ShooterGame,ShooterGame_BE -ErrorAction SilentlyContinue) { throw 'Close ARK before applying or restoring the engine patch.' }
}
function Hash([string]$Path) { return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash }
function Read-Ini([string]$Path) {
    $bytes=[IO.File]::ReadAllBytes($Path)
    $offset=0
    if($bytes.Length -ge 3 -and $bytes[0] -eq 239 -and $bytes[1] -eq 187 -and $bytes[2] -eq 191) { $enc=[Text.UTF8Encoding]::new($true,$true); $offset=3 }
    elseif($bytes.Length -ge 2 -and $bytes[0] -eq 255 -and $bytes[1] -eq 254) {
        if($bytes.Length -ge 4 -and $bytes[2] -eq 0 -and $bytes[3] -eq 0) {throw "UTF-32 unsupported: $Path"}
        $enc=[Text.UnicodeEncoding]::new($false,$true,$true); $offset=2
    }
    elseif($bytes.Length -ge 2 -and $bytes[0] -eq 254 -and $bytes[1] -eq 255) { $enc=[Text.UnicodeEncoding]::new($true,$true,$true); $offset=2 }
    else { $enc=[Text.UTF8Encoding]::new($false,$true) }
    $raw=$enc.GetString($bytes,$offset,$bytes.Length-$offset)
    if($raw.Contains([string][char]0)) {throw "Unsupported config encoding: $Path"}
    return [pscustomobject]@{Text=$raw;Encoding=$enc}
}
function Entries([string]$Text,[string]$Path) {
    $section=''
    foreach($line in [regex]::Matches($Text,'[^\r\n]*(?:\r\n|\n|\r|$)')) {
        if($line.Length -eq 0) {continue}
        $body=$line.Value.TrimEnd([char]13,[char]10)
        if($body -match '^\s*\[([^\]]+)\]\s*(?:;.*)?$') {$section=$Matches[1].Trim();continue}
        if($body -match '^\s*([A-Za-z0-9_.]+)\s*=\s*([^;#]*?)(?:\s*[;#].*)?$') {
            [pscustomobject]@{Section=$section;Key=$Matches[1];Value=$Matches[2].Trim();Source=$Path;Offset=$line.Index;Length=$body.Length;Body=$body}
        }
    }
}
function Write-Atomic([string]$Text,[Text.Encoding]$Encoding,[string]$Expected,[string]$Backup) {
    $temp="$ini.$stamp.tmp"
    try {
        [IO.File]::WriteAllText($temp,$Text,$Encoding)
        EnsureClosed
        if((Hash $ini) -ne $Expected) {throw 'Engine.ini changed during preview. No patch applied.'}
        [IO.File]::Replace($temp,$ini,$Backup)
    } finally { if(Test-Path -LiteralPath $temp) {Remove-Item -LiteralPath $temp -Force} }
}
try {
    Log "ARK Engine Patch v$version | experimental, no graphics preset changes"
    if(-not $ArkRoot) {$ArkRoot=Resolve-Ark}
    $ArkRoot=$ArkRoot.Trim().Trim('"')
    if(-not (TestRoot $ArkRoot)) {throw 'ShooterGame.exe not found.'}
    $ArkRoot=(Resolve-Path -LiteralPath $ArkRoot).Path
    $ini=Join-Path $ArkRoot 'ShooterGame\Saved\Config\WindowsNoEditor\Engine.ini'
    if(-not (Test-Path -LiteralPath $ini -PathType Leaf)) {throw 'Engine.ini is missing. Start and close ARK first.'}
    $manifest=Join-Path (Split-Path -Parent (Split-Path -Parent $ArkRoot)) 'appmanifest_346110.acf'
    $build='unknown'
    if((Test-Path -LiteralPath $manifest -PathType Leaf) -and ((Get-Content -LiteralPath $manifest -Raw) -match '"buildid"\s+"(\d+)"')) {$build=$Matches[1]}
    Log "Build: $build | target: 21291776"
    Log "Engine.ini: $ini"
    $backupDir=Join-Path $ArkRoot 'ARK-Performance-Backups\EnginePatch'
    $active=Join-Path $backupDir 'active.json'
    if($Mode -eq 'Menu') {
        Write-Host '1 - Preview streaming time budgets'
        Write-Host '2 - Apply streaming time budgets'
        Write-Host '3 - Preview priority loading budget'
        Write-Host '4 - Apply priority loading budget'
        Write-Host '5 - Restore active patch'
        Write-Host '6 - Status'
        Write-Host '0 - Exit'
        switch(Read-Host 'Select') {
            '1' {$Mode='Preview';$Experiment='Streaming'}
            '2' {$Mode='Apply';$Experiment='Streaming'}
            '3' {$Mode='Preview';$Experiment='Priority'}
            '4' {$Mode='Apply';$Experiment='Priority'}
            '5' {$Mode='Restore'}
            '6' {$Mode='Status'}
            default {return}
        }
    }
    if($Mode -eq 'Status') {
        if(Test-Path -LiteralPath $active) {Get-Content -LiteralPath $active;Log "Current SHA256: $(Hash $ini)"}
        else {Log 'No active engine patch.'}
        return
    }
    if($Mode -eq 'Restore') {
        EnsureClosed
        if(-not (Test-Path -LiteralPath $active -PathType Leaf)) {throw 'No active engine patch.'}
        $state=Get-Content -LiteralPath $active -Raw | ConvertFrom-Json
        if((Hash $ini) -ne $state.After) {throw "Engine.ini has changed since patch. Automatic restore refused. Original: $($state.Backup)"}
        if((Hash $state.Backup) -ne $state.Before) {throw 'Backup hash mismatch.'}
        $temp="$ini.$stamp.tmp"
        try {
            Copy-Item -LiteralPath $state.Backup -Destination $temp
            EnsureClosed
            if((Hash $ini) -ne $state.After) {throw 'Engine.ini changed during restore.'}
            [IO.File]::Replace($temp,$ini,(Join-Path $backupDir "before-restore-$stamp.ini"))
            if((Hash $ini) -ne $state.Before) {throw 'Restore hash mismatch.'}
            Remove-Item -LiteralPath $active
        } finally {if(Test-Path -LiteralPath $temp) {Remove-Item -LiteralPath $temp -Force}}
        Log 'Original Engine.ini restored byte-for-byte.'
        return
    }
    $paths=@(
        'Engine\Config\BaseEngine.ini',
        'Engine\Config\Windows\BaseWindowsEngine.ini',
        'ShooterGame\Config\DefaultEngine.ini',
        'Engine\Config\Windows\WindowsEngine.ini',
        'ShooterGame\Config\Windows\WindowsEngine.ini',
        'ShooterGame\Saved\Config\WindowsNoEditor\Engine.ini'
    )
    $all=@()
    $hashes=@{}
    foreach($rel in $paths) {
        $path=Join-Path $ArkRoot $rel
        if(Test-Path -LiteralPath $path -PathType Leaf) {
            $hashes[$path]=Hash $path
            $doc=Read-Ini $path
            $all+=@(Entries $doc.Text $path)
            if((Hash $path) -ne $hashes[$path]) {throw "Config changed while reading: $path"}
        }
    }
    $local=Read-Ini $ini
    $before=$hashes[$ini]
    if((Hash $ini) -ne $before) {throw 'Engine.ini changed while reading.'}
    $newline=[Environment]::NewLine
    $nlMatch=[regex]::Match($local.Text,'\r\n|\n|\r')
    if($nlMatch.Success) {$newline=$nlMatch.Value}
    $desired=if($Experiment -eq 'Streaming') {
        [ordered]@{AsyncLoadingTimeLimit=3.0;LevelStreamingActorsUpdateTimeLimit=3.0}
    } else {[ordered]@{PriorityAsyncLoadingExtraTime=10.0}}
    $changes=@()
    foreach($key in $desired.Keys) {
        $matches=@($all | Where-Object {
            ($_.Section -ieq '/Script/Engine.Engine' -and $_.Key -ieq $key) -or
            ($_.Section -ieq '/Script/Engine.StreamingSettings' -and ($_.Key -ieq "s.$key" -or $_.Key -ieq $key)) -or
            ($_.Section -ieq 'SystemSettings' -and $_.Key -ieq "s.$key")
        })
        if($matches.Count -eq 0) {Log "SKIP $key : no declaration found in installed INIs";continue}
        $forms=@($matches | ForEach-Object {"$($_.Section)|$($_.Key)".ToLowerInvariant()} | Select-Object -Unique)
        if($forms.Count -ne 1) {Log "SKIP $key : conflicting configuration forms";continue}
        $last=$matches[-1]
        $localMatches=@($matches | Where-Object {$_.Source -ieq $ini})
        if($localMatches.Count -gt 1) {Log "SKIP $key : duplicate entries in Engine.ini";continue}
        [double]$value=0
        if(-not [double]::TryParse($last.Value,[Globalization.NumberStyles]::Float,[Globalization.CultureInfo]::InvariantCulture,[ref]$value) -or [double]::IsNaN($value) -or [double]::IsInfinity($value) -or $value -le 0) {Log "SKIP $key : non-positive or nonnumeric setting";continue}
        $new=[Math]::Min($value,[double]$desired[$key])
        if($new -eq $value) {Log "KEEP $key : $value";continue}
        $newText=$new.ToString('0.0###',[Globalization.CultureInfo]::InvariantCulture)
        $changes+= [pscustomobject]@{Section=$last.Section;Key=$last.Key;Old=$last.Value;New=$newText;Source=$last.Source;Local=($localMatches | Select-Object -First 1)}
        Log ("CHANGE [{0}] {1}: {2} -> {3} ms | {4}" -f $last.Section,$last.Key,$last.Value,$newText,$last.Source)
    }
    if($changes.Count -eq 0) {Log 'No evidence-backed changes available. Use the Engine Audit; no files modified.';return}
    $updated=$local.Text
    foreach($change in @($changes | Where-Object {$null -ne $_.Local} | Sort-Object {$_.Local.Offset} -Descending)) {
        $entry=$change.Local
        $body=[regex]::Replace($entry.Body,'^(\s*[^=]+=\s*)[^;#]*?(\s*(?:[;#].*)?)$', [Text.RegularExpressions.MatchEvaluator]{param($m) $m.Groups[1].Value+$change.New+$m.Groups[2].Value})
        $updated=$updated.Remove($entry.Offset,$entry.Length).Insert($entry.Offset,$body)
    }
    foreach($group in @($changes | Where-Object {$null -eq $_.Local} | Group-Object Section)) {
        $header='(?im)^\s*\['+[regex]::Escape($group.Name)+'\]\s*(?:;[^\r\n]*)?(?:\r\n|\n|\r|$)'
        $headers=[regex]::Matches($updated,$header)
        if($headers.Count -gt 1) {throw "Ambiguous repeated section: $($group.Name)"}
        $block=($group.Group | ForEach-Object {"$($_.Key)=$($_.New)"}) -join $newline
        if($headers.Count -eq 1) {
            $at=$headers[0].Index+$headers[0].Length
            $prefix=if($at -gt 0 -and $updated[$at-1] -notin @([char]10,[char]13)) {$newline} else {''}
            $updated=$updated.Insert($at,$prefix+$block+$newline)
        } else {$updated+=$newline+$newline+"[$($group.Name)]"+$newline+$block+$newline}
    }
    Log 'Tradeoff: shorter per-frame loading budgets can reduce hitches but may increase total loading time or delay resource appearance. No guaranteed FPS improvement.'
    if($Mode -eq 'Preview') {Log 'Preview only. No game files modified.';return}
    EnsureClosed
    if(Test-Path -LiteralPath $active) {throw 'Restore the current engine patch before applying another experiment.'}
    if($build -ne '21291776') {
        if((Read-Host 'Untested build. Type YES to proceed') -cne 'YES') {return}
    }
    if((Read-Host 'Apply only the listed experimental engine changes? Type YES') -cne 'YES') {return}
    foreach($path in $hashes.Keys) {if((Hash $path) -ne $hashes[$path]) {throw "Configuration changed since preview: $path"}}
    New-Item -ItemType Directory -Path $backupDir -Force | Out-Null
    $backup=Join-Path $backupDir "original-$stamp.ini"
    Write-Atomic $updated $local.Encoding $before $backup
    $after=Hash $ini
    [pscustomobject]@{Version=$version;Build=$build;Experiment=$Experiment;Backup=$backup;Before=$before;After=$after;Changes=$changes | Select-Object Section,Key,Old,New,Source} | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $active -Encoding UTF8
    Log "Applied. Original: $backup"
    Log "Restore using option 5. Log: $log"
} catch {Log "ERROR: $($_.Exception.Message)";exit 1}
