@echo off
setlocal enabledelayedexpansion

:: start-all.bat
:: Windows version of the VBSC startup script
:: Starts Vault, Server, and single Client Backend + Frontend
:: Supports --clean, --clean-all, --clean-full switches

set "ROOT_DIR=%~dp0"
cd /d "%ROOT_DIR%"

:: Set ESC for colors
for /f "tokens=1,2 delims=#" %%a in ('"prompt #$H#$E# & echo on & for %%b in (1) do rem"') do set "ESC=%%b"
set "GREEN=%ESC%[92m"
set "BLUE=%ESC%[94m"
set "YELLOW=%ESC%[93m"
set "RED=%ESC%[91m"
set "CYAN=%ESC%[36m"
set "NC=%ESC%[0m"

echo %CYAN%━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━%NC%
echo    %GREEN%🚀 VBSC Zero-Trust System Startup (Windows)%NC%
echo %CYAN%━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━%NC%

:: 1. Check Dependencies
echo [%BLUE%INFO%NC%] Checking dependencies...

where mvn >nul 2>nul
if %errorlevel% neq 0 (
    echo %RED%[ERROR] Maven (mvn^) not found.%NC%
    pause
    exit /b 1
)

where npm >nul 2>nul
if %errorlevel% neq 0 (
    echo %RED%[ERROR] Node.js/NPM (npm^) not found.%NC%
    pause
    exit /b 1
)

:: 2. Handle Vault Master Key
set "VAULT_KEY_FILE=%ROOT_DIR%.vault_master_key"
if exist "%VAULT_KEY_FILE%" goto :load_key
echo [%BLUE%INFO%NC%] Generating Vault Master Key...
powershell -Command "$chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789'; $res = -join (1..32 | ForEach-Object { $chars[(Get-Random -Maximum $chars.Length)] }); [System.IO.File]::WriteAllText('%VAULT_KEY_FILE%', $res)"
:load_key
set /p VAULT_MASTER_KEY=<"%VAULT_KEY_FILE%"
for /f "tokens=*" %%a in ("%VAULT_MASTER_KEY%") do set "VAULT_MASTER_KEY=%%a"

:: 3. Parse Arguments
set "CLEAN_CLIENTS=false"
set "CLEAN_VAULT_DB=false"
set "CLEAN_VAULT_IDENTITY=false"
set "CLEAN_ROOT_IDENTITY=false"

:parse_args
if "%~1"=="" goto :end_parse_args
if /i "%~1"=="--help" goto :show_help
if /i "%~1"=="-h" goto :show_help
if /i "%~1"=="--clean" set "CLEAN_CLIENTS=true" & set "CLEAN_VAULT_DB=true" & set "CLEAN_VAULT_IDENTITY=true"
if /i "%~1"=="--clean-all" set "CLEAN_CLIENTS=true" & set "CLEAN_VAULT_DB=true" & set "CLEAN_VAULT_IDENTITY=true"
if /i "%~1"=="--clean-full" set "CLEAN_CLIENTS=true" & set "CLEAN_VAULT_DB=true" & set "CLEAN_VAULT_IDENTITY=true" & set "CLEAN_ROOT_IDENTITY=true"
shift
goto :parse_args

:show_help
echo VBSC System Startup Help
echo.
echo Usage: .\start-all.bat [switches]
echo.
echo Switches:
echo   --clean        Reset client DBs and transparency logs (keep identities)
echo   --clean-all    Alias for --clean
echo   --clean-full   Total system reset (deletes root signing keys + data)
echo   --help, -h     Show this help message
exit /b 0
:end_parse_args

:: 4. Cleanup Logic
if "%CLEAN_CLIENTS%"=="true" (
    echo [%YELLOW%CLEAN%NC%] Cleaning client SQLite databases...
    del /q "%ROOT_DIR%new-client-side\*.sqlite" 2>nul
)
if "%CLEAN_ROOT_IDENTITY%"=="true" (
    echo [%RED%RESET%NC%] Deleting Root Signing Identity...
    del /q "%ROOT_DIR%vault-authority-service\vault.signing.bin" 2>nul
)
if "%CLEAN_VAULT_IDENTITY%"=="true" (
    echo [%YELLOW%ROTATE%NC%] Cycling Encryption Identity...
    del /q "%ROOT_DIR%vault-authority-service\vault.identity" 2>nul
)
if "%CLEAN_VAULT_DB%"=="true" (
    echo [%YELLOW%CLEAN%NC%] Resetting MySQL Transparency Logs...
    set "MYSQL_CMD=mysql"
    set "MYSQL_FOUND=false"
    where !MYSQL_CMD! >nul 2>nul
    if !errorlevel! equ 0 (
        set "MYSQL_FOUND=true"
    ) else (
        if exist "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" (
            set "MYSQL_CMD="C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe""
            set "MYSQL_FOUND=true"
        ) else if exist "C:\Program Files\MySQL\MySQL Server 8.1\bin\mysql.exe" (
            set "MYSQL_CMD="C:\Program Files\MySQL\MySQL Server 8.1\bin\mysql.exe""
            set "MYSQL_FOUND=true"
        ) else (
            echo %YELLOW%[WARN]%NC% mysql command not found, skipping DB reset.
        )
    )

    if "!MYSQL_FOUND!"=="true" (
        !MYSQL_CMD! -u root -p2003 -e "DROP DATABASE IF EXISTS vault_authority_db; CREATE DATABASE vault_authority_db;" 2>nul
        if !errorlevel! equ 0 (
            echo %GREEN%✓%NC% MySQL database reset.
        )
    )
)

if "%CLEAN_CLIENTS%"=="true" (
    echo [%YELLOW%CLEAN%NC%] Resetting Server Messaging State...
    rmdir /s /q "%ROOT_DIR%server-side\data" 2>nul
    mkdir "%ROOT_DIR%server-side\data" 2>nul
    
    echo [%YELLOW%CLEAN%NC%] Clearing Logs...
    rmdir /s /q "%ROOT_DIR%server-side\logs" 2>nul
    rmdir /s /q "%ROOT_DIR%vault-authority-service\logs" 2>nul
    rmdir /s /q "%ROOT_DIR%new-client-side\logs" 2>nul
)

echo.
echo %YELLOW%Starting Services...%NC%

:: 5. Start Vault Authority
netstat -ano | findstr /C:":8081 " | findstr LISTENING >nul
if !errorlevel! neq 0 (
    echo [%BLUE%1/4%NC%] Starting Vault Authority (8081^)...
    start "Vault Authority" cmd /k "cd /d "%ROOT_DIR%vault-authority-service" && set "VAULT_MASTER_KEY=%VAULT_MASTER_KEY%" && mvn spring-boot:run"
    timeout /t 5 >nul
)

:: 6. Start Server Relay
netstat -ano | findstr /C:":8443 " | findstr LISTENING >nul
if !errorlevel! neq 0 (
    echo [%BLUE%2/4%NC%] Starting Server Relay (8443^)...
    start "Server Relay" cmd /k "cd /d "%ROOT_DIR%server-side" && mvn spring-boot:run"
    timeout /t 3 >nul
)

:: 7. Start Client Backend
netstat -ano | findstr /C:":8082 " | findstr LISTENING >nul
if !errorlevel! neq 0 (
    echo [%BLUE%3/4%NC%] Starting Client Backend (8082^)...
    start "Client Backend (8082^)" cmd /k "cd /d "%ROOT_DIR%new-client-side" && mvn spring-boot:run"
)

:: 8. Start Client Frontend
netstat -ano | findstr /C:":5173 " | findstr LISTENING >nul
if !errorlevel! neq 0 (
    echo [%BLUE%4/4%NC%] Starting Client Frontend (5173^)...
    start "Client Frontend (5173^)" cmd /k "cd /d "%ROOT_DIR%new-client-side\frontend" && npm run dev"
)

echo.
echo %GREEN%✅ All services are starting in separate windows!%NC%
echo.
echo %RED%[EXIT] Press any key to SHUTDOWN all services and close terminals...%NC%
pause >nul

:: Cleanup: Kill all project-related windows
echo [STOP] Terminating Client, Relay, and Vault...
taskkill /F /FI "WINDOWTITLE eq Client Backend (8082)*" /T >nul 2>&1
taskkill /F /FI "WINDOWTITLE eq Client Frontend (5173)*" /T >nul 2>&1
taskkill /F /FI "WINDOWTITLE eq Server Relay (9443)*" /T >nul 2>&1
taskkill /F /FI "WINDOWTITLE eq Vault Authority (8081)*" /T >nul 2>&1

echo %GREEN%✓%NC% All terminals closed. System offline.
exit /b 0
