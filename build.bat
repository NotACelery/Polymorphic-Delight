@echo off
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0" || exit /b 1
title Polymorphic Delight - neoforge-1.21.1

where powershell.exe >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Windows PowerShell no disponible.
    if /i not "%~1"=="--no-pause" pause
    exit /b 1
)

powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\run-build.ps1"
set "RESULT=%ERRORLEVEL%"
echo.
if "%RESULT%"=="0" (
    echo [OK] Compilacion completada. JAR en la carpeta dist.
) else (
    echo [ERROR] Compilacion fallida. Codigo: %RESULT%. Revisa la carpeta build-logs.
)
if /i not "%~1"=="--no-pause" pause
exit /b %RESULT%
