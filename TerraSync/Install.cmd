@echo off
setlocal
cd /d "%~dp0"
where dotnet.exe >nul 2>&1
if errorlevel 1 (
  echo Install .NET 10 SDK first:
  echo winget install --id Microsoft.DotNet.SDK.10 -e
  pause
  exit /b 1
)
where git.exe >nul 2>&1
if errorlevel 1 (
  echo Install Git for Windows with Git Credential Manager first.
  pause
  exit /b 1
)
tasklist /FI "IMAGENAME eq TerraSync.exe" /NH | find /I "TerraSync.exe" >nul
if not errorlevel 1 (
  echo Exit old TerraSync using its tray menu, then run this installer again.
  pause
  exit /b 1
)
schtasks /Query /TN "TerraIDe-AutoSync" >nul 2>&1
if not errorlevel 1 (
  echo Old scheduled sync exists. Disable it before continuing.
  pause
  exit /b 1
)
set "TARGET=%LOCALAPPDATA%\TerraSync\app"
dotnet publish "%~dp0TerraSync.csproj" -c Release -r win-x64 --self-contained false -o "%TARGET%"
if errorlevel 1 (
  echo Build failed.
  pause
  exit /b 1
)
start "" "%TARGET%\TerraSync.exe"
exit /b 0
