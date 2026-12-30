param(
    [string]$TvHost = $env:TV_HOST,
    [switch]$Uninstall
)
$ErrorActionPreference = 'Stop'
if (-not $TvHost) { throw 'pass -TvHost <tv ip> or set $env:TV_HOST' }
$adb = if (Get-Command adb -ErrorAction SilentlyContinue) { 'adb' } else { throw 'adb not found on PATH (install Android platform-tools)' }
$target = if ($TvHost -match ':') { $TvHost } else { "$TvHost`:5555" }
& $adb connect $target | Out-Null
$pkg = 'io.github.divakar.admute'
$svc = "$pkg/io.github.divakar.admute.AdMuteListener"
function Tv([string]$cmd) {
    & $adb -s $target shell $cmd
    if ($LASTEXITCODE) { throw "adb shell failed: $cmd" }
}

if ($Uninstall) {
    Tv "cmd notification disallow_listener '$svc' 2>/dev/null; true"
    Tv ('s=$(settings get secure enabled_notification_listeners); s=$(echo ":$s:" | sed "s#:' + $svc + ':#:"); s=${s#:}; s=${s%:}; if [ -z "$s" ] || [ "$s" = null ]; then settings delete secure enabled_notification_listeners; else settings put secure enabled_notification_listeners "$s"; fi')
    Tv "pm uninstall $pkg"
    return
}

Push-Location $PSScriptRoot
$ErrorActionPreference = 'Continue'
try {
    & .\gradlew.bat assembleRelease -q
} finally {
    Pop-Location
}
if ($LASTEXITCODE) { throw 'build failed (JDK 17 and Android SDK 34 needed)' }
$ErrorActionPreference = 'Stop'
$apk = Join-Path $PSScriptRoot 'app\build\outputs\apk\release\app-release.apk'
& $adb -s $target install -r $apk
if ($LASTEXITCODE) { throw 'install failed' }
Tv ('s=$(settings get secure enabled_notification_listeners); case ":$s:" in *":' + $svc + ':"*) ;; *) if [ -z "$s" ] || [ "$s" = null ]; then s="' + $svc + '"; else s="$s:' + $svc + '"; fi; settings put secure enabled_notification_listeners "$s";; esac')
Tv "cmd notification allow_listener '$svc' >/dev/null 2>&1; true"
Tv "cmd appops set $pkg APP_AUTO_START allow 2>/dev/null; true"
Tv "am start -n $pkg/.MainActivity >/dev/null; true"
Write-Host 'Installed. Ad Mute is open on the TV.'
