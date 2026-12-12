# Run a MicRoute command on the connected phone.
#   .\microute.ps1 perm     -> quick check: does ADB have the routing permission?
#   .\microute.ps1 check    -> real test: try to set + clear the mic preference
#   .\microute.ps1 set      -> force call-type recording to the phone's built-in mic
#   .\microute.ps1 clear    -> undo (also undone automatically by restarting the phone)
#   .\microute.ps1 status   -> show current preference
#   .\microute.ps1 dump     -> save audio diagnostics (run DURING a WhatsApp call)
param([Parameter(Mandatory)][ValidateSet('perm','check','set','clear','status','dump')][string]$Command)

$adb  = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$here = $PSScriptRoot

$devices = (& $adb devices) -match "`tdevice$"
if (-not $devices) { Write-Host 'No phone connected (or USB debugging not allowed on the phone).'; exit 1 }

switch ($Command) {
    'perm' {
        $line = & $adb shell dumpsys package com.android.shell | Select-String 'MODIFY_AUDIO_ROUTING'
        if ($line) { Write-Host "ADB shell HAS the permission:`n$line" }
        else       { Write-Host 'ADB shell does NOT list MODIFY_AUDIO_ROUTING.' }
    }
    'dump' {
        $stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
        $dir = Join-Path $here "dumps\$stamp"
        New-Item -ItemType Directory -Force $dir | Out-Null
        & $adb shell dumpsys audio              | Out-File -Encoding utf8 "$dir\dumpsys_audio.txt"
        & $adb shell dumpsys media.audio_policy | Out-File -Encoding utf8 "$dir\audio_policy.txt"
        & $adb shell getprop ro.build.version.release | Out-File -Encoding utf8 "$dir\android_version.txt"
        & $adb shell getprop ro.product.model        | Out-File -Encoding utf8 "$dir\model.txt"
        Write-Host "Saved diagnostics to $dir"
    }
    default {
        & $adb push "$here\microute.jar" /data/local/tmp/microute.jar | Out-Null
        & $adb shell "CLASSPATH=/data/local/tmp/microute.jar app_process / MicRoute $Command"
    }
}
