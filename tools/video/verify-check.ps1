# Restricted to a fresh hosted CI VM. No changes to the developer's Program Files.
$ErrorActionPreference = 'Stop'
if ($env:GITHUB_ACTIONS -ne 'true' -or $env:PIXROOST_RUNNER -ne 'github-hosted') { throw 'Disposable runner required' }
$work = Join-Path $env:RUNNER_TEMP 'personal-check'
$root = 'C:\Program Files\Pixroost Video Check'
if (Test-Path -LiteralPath $root) { throw 'Unexpected previous installation' }
$sample = 'apps\desktop\build\decoder-test\repeated.mp4'
& "$PSScriptRoot\build-check.ps1" -Output $work -Sample $sample
function Test-Launcher([string]$Image, [int]$Expected) {
    $p = Start-Process -FilePath "$Image\Pixroost.exe" -WindowStyle Hidden -ArgumentList '--check-video-installation' -PassThru
    if (!$p.WaitForExit(90000)) { throw 'Timed out testing packaged launcher' }
    if ($p.ExitCode -ne $Expected) { throw "Launcher returned $($p.ExitCode), expected $Expected" }
    Write-Host "Installed launcher check: $Expected"
}
Test-Launcher "$work\private\stage" 3
$install = Start-Process -FilePath "$work\private\Pixroost-Video-Check-x64.exe" -WindowStyle Hidden -ArgumentList '/VERYSILENT','/SUPPRESSMSGBOXES','/NORESTART','/SP-' -Wait -PassThru
if ($install.ExitCode) { throw "Installation failed: $($install.ExitCode)" }
Test-Launcher $root 0
$probe = Join-Path $root 'engine\extra-module.test'
New-Item -ItemType File -Path $probe | Out-Null
try { Test-Launcher $root 3 } finally { Remove-Item -LiteralPath $probe }
Test-Launcher $root 0
