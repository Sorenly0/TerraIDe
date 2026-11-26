@echo off
setlocal
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0ARK-StartupDiagnostics.ps1" %*
set "ARK_EXIT=%ERRORLEVEL%"
if not "%ARK_EXIT%"=="0" echo Failed with exit code %ARK_EXIT%.
pause
exit /b %ARK_EXIT%
