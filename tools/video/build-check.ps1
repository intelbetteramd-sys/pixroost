# Local, non-elevated build only. This never installs the resulting application.
param(
    [Parameter(Mandatory=$true)][string]$Output,
    [Parameter(Mandatory=$true)][string]$Sample
)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT' -or $env:PROCESSOR_ARCHITECTURE -ne 'AMD64') { throw 'Windows x64 required' }
$work = (New-Item -ItemType Directory -Path $Output).FullName
function Receive-CheckedFile([string]$Url, [string]$Name, [string]$Digest) {
    $target = Join-Path $work $Name
    curl.exe -fsSL --retry 3 --proto '=https' --proto-redir '=https' $Url -o $target
    if ($LASTEXITCODE -or (Get-FileHash -LiteralPath $target).Hash -ne $Digest) { throw "Download or digest failed: $Name" }
}

Receive-CheckedFile 'https://api.nuget.org/v3-flatcontainer/videolan.libvlc.windows/3.0.24/videolan.libvlc.windows.3.0.24.nupkg' 'engine.nupkg' '3DA3F37EE2B2B10E5C788D830A3B513658C36521EA1B0F966ED86EB69F41EF3C'
Receive-CheckedFile 'https://raw.githubusercontent.com/videolan/vlc/3.0.24/COPYING.LIB' 'COPYING.LIB' 'DC626520DCD53A22F727AF3EE42C770E56C97A64FE3ADB063799D8AB032FE551'
Receive-CheckedFile 'https://github.com/jrsoftware/issrc/releases/download/is-7_1_1/innosetup-7.1.1-x64.exe' 'compiler.exe' '8A5A6711C3766A6E5FB74F280BA0E3551E719CE94538D901FDBD1F8F9920B3F0'
if ((Get-AuthenticodeSignature -LiteralPath "$work\compiler.exe").Status -ne 'Valid') { throw 'Invalid compiler signature' }
$argsCompiler = @('/PORTABLE=1','/CURRENTUSER','/VERYSILENT','/SUPPRESSMSGBOXES','/NORESTART','/NOICONS','/SP-',('/DIR="' + $work + '\compiler"'))
$p = Start-Process -FilePath "$work\compiler.exe" -WindowStyle Hidden -ArgumentList $argsCompiler -PassThru -Wait
if ($p.ExitCode -ne 0) { throw 'Compiler extraction failed' }
$image = Join-Path $PSScriptRoot '..\..\apps\desktop\build\compose\binaries\main\app\Pixroost'
python -B "$PSScriptRoot\candidate.py" windows --image $image --output "$work\private" --nuget "$work\engine.nupkg" --license "$work\COPYING.LIB" --sample $Sample --compiler "$work\compiler\ISCC.exe"
if ($LASTEXITCODE) { throw 'Candidate build failed' }
Get-FileHash -LiteralPath "$work\private\Pixroost-Video-Check-x64.exe"
