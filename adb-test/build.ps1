# Builds MicRoute.java into microute.jar (Android dex) for running via app_process.
$ErrorActionPreference = 'Stop'
$here  = $PSScriptRoot
$jdk   = 'C:\Program Files\Android\Android Studio\jbr\bin'
$d8    = Join-Path $env:LOCALAPPDATA 'Android\Sdk\cmdline-tools\latest\bin\d8.bat'
$out   = Join-Path $here 'build'

$env:JAVA_HOME = Split-Path $jdk -Parent
$env:Path = "$jdk;$env:Path"

if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force "$out\classes" | Out-Null

& "$jdk\javac.exe" --release 8 -nowarn -d "$out\classes" "$here\src\MicRoute.java"
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

& $d8 --min-api 30 --output "$here\microute.jar" "$out\classes\MicRoute.class"
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host "Built $here\microute.jar"
