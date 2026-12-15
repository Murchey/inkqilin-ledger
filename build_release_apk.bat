@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

rem Build a signed release APK with the public debug keystore in this repository.
rem Usage: build_release_apk.bat [versionName] [versionCode]
rem   versionName  defaults to the value in app\build.gradle.kts
rem   versionCode  defaults to the value in app\build.gradle.kts; pass a higher
rem                numeric value only when a local test needs to upgrade an
rem                already installed app
rem Output: dist\release\InkQilin-ledgerV<versionName>.apk

set "GRADLEW=%~dp0gradlew.bat"
set "APK_SRC=%~dp0app\build\outputs\apk\release\app-release.apk"
set "DIST_DIR=%~dp0dist\release"

rem Read the default versionName from app\build.gradle.kts.
set "DEFAULT_VERSION="
for /f tokens^=2^ delims^=^" %%V in ('findstr /c:"?:" "app\build.gradle.kts"') do set "DEFAULT_VERSION=%%V"
if not defined DEFAULT_VERSION (
    echo [ERROR] Cannot read versionName from app\build.gradle.kts
    exit /b 1
)

set "APP_VERSION=%~1"
if "%APP_VERSION%"=="" set "APP_VERSION=%DEFAULT_VERSION%"
set "APP_VERSION_CODE=%~2"

if not "%APP_VERSION_CODE%"=="" (
    for /f "delims=0123456789" %%A in ("%APP_VERSION_CODE%") do (
        echo [ERROR] versionCode must contain digits only: %APP_VERSION_CODE%
        exit /b 1
    )
)

if "%APP_VERSION_CODE%"=="" (
    echo [WARN] versionCode was not specified; the default Gradle versionCode will be used.
    echo [WARN] Pass a higher versionCode as the second argument to upgrade an installed app.
)

echo Building release APK ^(version %APP_VERSION%^) ...
set "VERSION_ARGS=-PappVersionName=%APP_VERSION%"
if not "%APP_VERSION_CODE%"=="" set "VERSION_ARGS=%VERSION_ARGS% -PappVersionCode=%APP_VERSION_CODE%"
call "%GRADLEW%" :app:assembleRelease %VERSION_ARGS%
if errorlevel 1 (
    echo [ERROR] Gradle build failed.
    exit /b 1
)

if not exist "%APK_SRC%" (
    echo [ERROR] Release APK not found: %APK_SRC%
    echo [ERROR] Check that the release build type has a signingConfig and the build succeeded.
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
echo [INFO] Release APK signed with signing\public-debug.keystore (public key; not debuggable).
endlocal
