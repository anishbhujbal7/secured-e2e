@echo off
setlocal enabledelayedexpansion

:: stop-all.bat
:: Terminates all VBSC services (Vault, Relay, Alice, Bob) and closes their terminals.

:: Set ESC for colors
for /f "tokens=1,2 delims=#" %%a in ('"prompt #$H#$E# & echo on & for %%b in (1) do rem"') do set "ESC=%%b"
set "GREEN=%ESC%[92m"
set "BLUE=%ESC%[94m"
set "RED=%ESC%[91m"
set "CYAN=%ESC%[36m"
set "NC=%ESC%[0m"

echo %CYAN%━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━%NC%
echo    %RED%🛑 VBSC System Shutdown%NC%
echo %CYAN%━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━%NC%

:: 1. Killing processes by Port (Most reliable)
echo [%BLUE%1/2%NC%] Force-killing processes on VBSC ports...
powershell -Command "Get-NetTCPConnection -LocalPort 8081, 8082, 8083, 8084, 8443, 9443, 5173, 5174 -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess -Unique | ForEach-Object { Stop-Process -Id $_ -Force -ErrorAction SilentlyContinue }"

:: 2. Killing by Window Title (Clears terminals)
echo [%BLUE%2/2%NC%] Closing VBSC terminal windows...
taskkill /F /FI "WINDOWTITLE eq Alice*" /T >nul 2>&1
taskkill /F /FI "WINDOWTITLE eq Bob*" /T >nul 2>&1
taskkill /F /FI "WINDOWTITLE eq Server Relay*" /T >nul 2>&1
taskkill /F /FI "WINDOWTITLE eq Vault*" /T >nul 2>&1

echo.
echo %GREEN%✅ All VBSC services have been stopped.%NC%
echo.
timeout /t 3
exit /b 0
