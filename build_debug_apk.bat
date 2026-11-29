@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

set "GRADLEW=%~dp0gradlew.bat"
set "APK_SRC=%~dp0app\build\outputs\apk\debug\app-debug.apk"
set "DIST_DIR=%~dp0dist"

rem Read versionName from app/build.gradle.kts so the file name always matches the build.
rem The line looks like:        versionName = "1.7.0"
set "APP_VERSION="
for /f tokens^=2^ delims^=^" %%V in ('findstr /c:"versionName" "app\build.gradle.kts"') do set "APP_VERSION=%%V"

if not defined APP_VERSION (
    echo [ERROR] Cannot read versionName from app\build.gradle.kts
    exit /b 1
)

echo Building debug APK ^(version %APP_VERSION%^) ...
call "%GRADLEW%" :app:assembleDebug
if errorlevel 1 (
    echo [ERROR] Gradle build failed.
    exit /b 1
)

if not exist "%APK_SRC%" (
    echo [ERROR] APK not found: %APK_SRC%
    exit /b 1
)

if not exist "%DIST_DIR%" mkdir "%DIST_DIR%"

set "APK_DST=%DIST_DIR%\InkQilin-ledgerV%APP_VERSION%.apk"
copy /y "%APK_SRC%" "%APK_DST%" >nul
if errorlevel 1 (
    echo [ERROR] Failed to copy APK to %APK_DST%
    exit /b 1
)

for %%F in ("%APK_DST%") do set "APK_SIZE=%%~zF"
echo [OK] %APK_DST% ^(%APK_SIZE% bytes^)
endlocal
