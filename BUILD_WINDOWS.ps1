param([switch]$NoClean)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location -LiteralPath $project

try {
    $versionLine = Select-String -Path (Join-Path $project 'gradle.properties') -Pattern '^mod_version=(.+)$' | Select-Object -First 1
    if (-not $versionLine) { throw 'mod_version отсутствует в gradle.properties' }
    $modVersion = $versionLine.Matches[0].Groups[1].Value.Trim()
    Write-Host "TerraIDE $modVersion | Fabric 1.21.10" -ForegroundColor Cyan

    $java = Get-Command 'java.exe' -ErrorAction SilentlyContinue
    $javac = Get-Command 'javac.exe' -ErrorAction SilentlyContinue
    if ((-not $java) -or (-not $javac)) {
        throw 'JDK 21 не найден. Установите JDK 21 и проверьте JAVA_HOME / PATH.'
    }
    $versionText = (& java -version 2>&1 | Out-String)
    if ($versionText -notmatch 'version\s+"21(?:[.\+"]|\s)') {
        throw "Нужна Java 21, обнаружено: $versionText"
    }
    Write-Host 'Java 21 обнаружена.' -ForegroundColor Green

    $gradle = $null
    $wrapper = Join-Path $project 'gradlew.bat'
    $localDistribution = Join-Path $project '.build-tools\gradle-8.14.6\bin\gradle.bat'
    $appDataDistribution = Join-Path $env:LOCALAPPDATA 'Gradle\gradle-8.14.6\bin\gradle.bat'
    if (Test-Path -LiteralPath $wrapper) {
        $gradle = $wrapper
    } elseif (Test-Path -LiteralPath $localDistribution) {
        $gradle = $localDistribution
    } elseif (Test-Path -LiteralPath $appDataDistribution) {
        $gradle = $appDataDistribution
    } else {
        $command = Get-Command 'gradle.bat' -ErrorAction SilentlyContinue
        if ($command) { $gradle = $command.Source }
    }

    if (-not $gradle) {
        Write-Host 'Gradle не найден. Скачиваю официальный Gradle 8.14.6...' -ForegroundColor Yellow
        $tools = Join-Path $project '.build-tools'
        New-Item -ItemType Directory -Force -Path $tools | Out-Null
        $download = Join-Path $tools 'gradle-8.14.6-bin.zip'
        Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-8.14.6-bin.zip' `
            -OutFile $download -UseBasicParsing
        Expand-Archive -LiteralPath $download -DestinationPath $tools -Force
        if (-not (Test-Path -LiteralPath $localDistribution)) {
            throw 'Не удалось распаковать Gradle 8.14.6.'
        }
        $gradle = $localDistribution
    }
    Write-Host "Использую: $gradle"
    if ($NoClean) { $taskArgs = @('build', '--no-daemon') }
    else { $taskArgs = @('clean', 'build', '--no-daemon') }
    & $gradle @taskArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle завершился с кодом $LASTEXITCODE. Проверьте ошибки выше."
    }
    $jarPath = Join-Path $project ("build\libs\terraide-$modVersion.jar")
    if (-not (Test-Path -LiteralPath $jarPath)) {
        throw 'Gradle завершился, но ожидаемый игровой JAR не появился.'
    }
    $out = Join-Path $project 'dist'
    New-Item -ItemType Directory -Force -Path $out | Out-Null
    $copy = Join-Path $out ("terraide-$modVersion.jar")
    Copy-Item -LiteralPath $jarPath -Destination $copy -Force
    Write-Host 'BUILD SUCCESSFUL' -ForegroundColor Green
    Write-Host "Игровой JAR: $copy" -ForegroundColor Green
    Write-Host 'Устанавливайте в mods инстанса Minecraft 1.21.10 Fabric.'
} catch {
    Write-Host "ОШИБКА СБОРКИ: $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
