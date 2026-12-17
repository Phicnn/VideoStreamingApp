<#
.SYNOPSIS
    Corrects the Android TV emulator guest clock without touching app data.

.DESCRIPTION
    The emulator guest clock drifts behind the host after the host sleeps. A stale guest clock makes
    TLS certificates look "not yet valid" (and time-stamped checks fail), so TMDb requests fail even
    though the emulator network is fine.

    This script compares the guest clock with the host clock and, when the drift exceeds
    -MaxDriftSeconds, sets the guest clock with `cmd alarm set-time`. That is the only mechanism that
    works on this image: `adb root` is refused (production build) and `adb shell date` cannot set the
    clock ("Operation not permitted").

    No uninstall, Clear Data, wipe, reboot or app restart is performed, so user data, install
    identity and signing are preserved. The app only reads the corrected clock on its next request;
    no APK install or code change is involved.

.PARAMETER Serial
    adb serial of the emulator. Defaults to emulator-5554.

.PARAMETER MaxDriftSeconds
    Allowed absolute difference in seconds before the script sets the clock. Defaults to 60.

.PARAMETER Report
    Only reports the current drift; never changes the clock.

.EXAMPLE
    .\tools\fix-emulator-clock.ps1

.EXAMPLE
    .\tools\fix-emulator-clock.ps1 -Serial emulator-5554 -Report

.NOTES
    Exit codes: 0 = in sync or corrected, 1 = no device / set failed, 2 = verification failed.
#>
[CmdletBinding()]
param(
    [string]$Serial = "emulator-5554",
    [int]$MaxDriftSeconds = 60,
    [switch]$Report
)

$ErrorActionPreference = "Stop"

function Resolve-Adb {
    $candidates = @()
    if ($env:LOCALAPPDATA) { $candidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe") }
    foreach ($root in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)) {
        if ($root) { $candidates += (Join-Path $root "platform-tools\adb.exe") }
    }
    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    $onPath = Get-Command adb -ErrorAction SilentlyContinue
    if ($onPath) { return $onPath.Source }
    throw "adb not found. Set ANDROID_HOME or add platform-tools to PATH."
}

function Get-GuestEpoch([string]$adb, [string]$serial) {
    $raw = & $adb -s $serial shell "date +%s" 2>$null
    $text = ("$raw").Trim()
    $value = 0L
    if (-not [long]::TryParse($text, [ref]$value)) {
        throw "Could not read the guest clock (adb returned '$text')."
    }
    return $value
}

function Format-Span([long]$seconds) {
    $abs = [math]::Abs($seconds)
    $hours = [math]::Floor($abs / 3600)
    $minutes = [math]::Floor(($abs % 3600) / 60)
    $rest = $abs % 60
    if ($hours -gt 0) { return "{0}h {1}m {2}s" -f $hours, $minutes, $rest }
    if ($minutes -gt 0) { return "{0}m {1}s" -f $minutes, $rest }
    return "{0}s" -f $rest
}

$adb = Resolve-Adb
$state = "offline"
try {
    $state = (& $adb -s $Serial get-state 2>$null | Out-String).Trim()
} catch {
    $state = "offline"
}
if ($state -ne "device") {
    Write-Host "[clock] $Serial is '$state', not 'device'. Start the existing AVD first." -ForegroundColor Red
    exit 1
}

$hostEpoch = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$guestEpoch = Get-GuestEpoch $adb $Serial
$drift = $hostEpoch - $guestEpoch

$direction = if ($drift -ge 0) { "behind" } else { "ahead of" }
Write-Host ("[clock] host={0}  guest={1}  drift={2} {3}" -f `
    ([DateTimeOffset]::FromUnixTimeSeconds($hostEpoch).ToLocalTime().ToString("yyyy-MM-dd HH:mm:ss")), `
    ([DateTimeOffset]::FromUnixTimeSeconds($guestEpoch).ToLocalTime().ToString("yyyy-MM-dd HH:mm:ss")), `
    (Format-Span $drift), $direction)

if ([math]::Abs($drift) -le $MaxDriftSeconds) {
    Write-Host "[clock] within $MaxDriftSeconds s; nothing to do." -ForegroundColor Green
    exit 0
}

if ($Report) {
    Write-Host "[clock] -Report given; the clock was not changed." -ForegroundColor Yellow
    exit 0
}

# A short forward bias absorbs the adb round-trip so the guest does not end up behind again.
$targetMs = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() + 700
& $adb -s $Serial shell "cmd alarm set-time $targetMs" 2>&1 | Out-Null

Start-Sleep -Milliseconds 800
$afterEpoch = Get-GuestEpoch $adb $Serial
$afterDrift = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds() - $afterEpoch

if ([math]::Abs($afterDrift) -gt 5) {
    Write-Host ("[clock] set-time did not stick; residual drift {0}." -f (Format-Span $afterDrift)) -ForegroundColor Red
    exit 2
}

Write-Host ("[clock] corrected; residual drift {0}. No data, install or reboot changed." -f (Format-Span $afterDrift)) -ForegroundColor Green
exit 0
