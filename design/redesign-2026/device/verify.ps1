param(
  [switch]$SkipBuild
)
$ErrorActionPreference = "Stop"
$root = "D:\Projects\vibecoding\inkqilin-ledger"
$adb = "C:\Users\Omnip\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$dev = "GM4XIV8TGABUTOPJ"
$apk = Join-Path $root "app\build\outputs\apk\debug\app-debug.apk"
$outDir = Join-Path $root "design\redesign-2026\device\verify"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

if (-not $SkipBuild) {
  Write-Host "=== build ===" -ForegroundColor Cyan
  Push-Location $root
  & ".\gradlew.bat" :app:assembleDebug --no-daemon 2>&1 | Select-Object -Last 25
  $code = $LASTEXITCODE
  Pop-Location
  if ($code -ne 0) { Write-Host "BUILD FAILED (exit $code)" -ForegroundColor Red; exit 1 }
  Write-Host "BUILD OK" -ForegroundColor Green
}

if (-not (Test-Path $apk)) { Write-Host "APK missing: $apk" -ForegroundColor Red; exit 1 }

Write-Host "=== install ===" -ForegroundColor Cyan
& $adb -s $dev install -r $apk 2>&1 | Select-Object -Last 3

Write-Host "=== launch + capture ===" -ForegroundColor Cyan
& $adb -s $dev shell am force-stop com.inkqilin.ledger
& $adb -s $dev shell am start -W -n com.inkqilin.ledger/.MainActivity 2>&1 | Select-String -Pattern "TotalTime|Status"
Start-Sleep -Seconds 6
& $adb -s $dev shell screencap -p /sdcard/verify_light.png
& $adb -s $dev pull /sdcard/verify_light.png (Join-Path $outDir "app-light.png") 2>&1 | Out-Null
& $adb -s $dev shell rm /sdcard/verify_light.png

Write-Host "=== dark mode pass ===" -ForegroundColor Cyan
& $adb -s $dev shell cmd uimode night yes | Out-Null
Start-Sleep -Milliseconds 700
& $adb -s $dev shell am force-stop com.inkqilin.ledger
& $adb -s $dev shell am start -W -n com.inkqilin.ledger/.MainActivity 2>&1 | Out-Null
Start-Sleep -Seconds 5
& $adb -s $dev shell screencap -p /sdcard/verify_dark.png
& $adb -s $dev pull /sdcard/verify_dark.png (Join-Path $outDir "app-dark.png") 2>&1 | Out-Null
& $adb -s $dev shell rm /sdcard/verify_dark.png
& $adb -s $dev shell cmd uimode night no | Out-Null
Write-Host ("night restored: " + (& $adb -s $dev shell cmd uimode night)) -ForegroundColor Green

Write-Host "=== crash check ===" -ForegroundColor Cyan
& $adb -s $dev logcat -d -b crash -t 200 2>&1 | Select-String -Pattern "inkqilin" -Context 0,3 | Select-Object -First 40

Get-ChildItem $outDir -Filter *.png | ForEach-Object { "  {0}  {1} bytes" -f $_.Name, $_.Length }
