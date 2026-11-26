@echo off
setlocal
if "%~1"=="" (
 powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0ARK-EnginePatch.ps1"
) else (
 powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0ARK-EnginePatch.ps1" %*
)
set "ARK_EXIT=%ERRORLEVEL%"
pause
exit /b %ARK_EXIT%
