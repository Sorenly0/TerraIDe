@echo off
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0ARK-EngineAudit.ps1" %*
set "ARK_EXIT=%ERRORLEVEL%"
pause
exit /b %ARK_EXIT%
