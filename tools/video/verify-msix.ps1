# Disposable windows-2025 runner only. Consumes the existing QA image, never publishes the package.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

if ($env:GITHUB_ACTIONS -ne 'true' -or $env:PIXROOST_RUNNER -ne 'github-hosted' -or
    $env:RUNNER_OS -ne 'Windows' -or $env:RUNNER_ARCH -ne 'X64' -or
    $env:ImageOS -notin @('win25', 'win25-vs2026') -or !$env:RUNNER_TEMP -or !$env:GITHUB_ENV) {
    throw 'Requires a disposable GitHub-hosted windows-2025 x64 VM.'
}

# Use the inbox Appx module directly, including when the workflow uses pwsh.
if ($PSVersionTable.PSEdition -eq 'Core') {
    & "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -File $PSCommandPath
    if ($LASTEXITCODE -ne 0) { throw "MSIX verification failed ($LASTEXITCODE)." }
    return
}

function Find-MakeAppx {
    $kits = Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Windows Kits\Installed Roots'
    $sdk = Get-ChildItem -LiteralPath (Join-Path $kits.KitsRoot10 'bin') -Directory |
        Where-Object { $_.Name -match '^10\.0\.\d+\.\d+$' } |
        Sort-Object { [version]$_.Name } -Descending |
        ForEach-Object { Join-Path $_.FullName 'x64\makeappx.exe' } |
        Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } |
        Select-Object -First 1
    if (!$sdk) { throw 'Windows SDK x64 MakeAppx.exe missing.' }
    return $sdk
}

function New-Logo([string]$Path, [int]$Size) {
    $bitmap = [Drawing.Bitmap]::new($Size, $Size)
    try {
        $graphics = [Drawing.Graphics]::FromImage($bitmap)
        try { $graphics.Clear([Drawing.Color]::Silver) } finally { $graphics.Dispose() }
        $bitmap.Save($Path, [Drawing.Imaging.ImageFormat]::Png)
    } finally { $bitmap.Dispose() }
}

function Assert-NoVlc([string]$Name, [switch]$InJar) {
    # Java packages named "plugins" and application classes are not native VLC modules.
    $module = '(^|[\\/])((lib)?vlc[^\\/]*\.(dll|exe|jar|so|dylib)|plugins\.dat|[^\\/]*_plugin\.dll)$'
    if ($Name -match $module -or (!$InJar -and $Name -match '(^|[\\/])(vlc|plugins)[\\/]')) {
        throw "Unexpected VLC or plugin payload: $Name"
    }
}

function Get-ImageInventory([string]$Root) {
    $hashes = @{}
    foreach ($file in Get-ChildItem -LiteralPath $Root -File -Recurse -Force) {
        $relative = $file.FullName.Substring($Root.Length + 1)
        Assert-NoVlc $relative
        if ($file.Extension -eq '.jar') {
            $jar = [IO.Compression.ZipFile]::OpenRead($file.FullName)
            try {
                foreach ($entry in $jar.Entries) { Assert-NoVlc $entry.FullName -InJar }
            } finally { $jar.Dispose() }
        }
        $hashes[$relative] = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash
    }
    foreach ($required in 'Pixroost.exe', 'runtime\bin\java.exe', 'runtime\bin\server\jvm.dll') {
        if (!$hashes.ContainsKey($required)) { throw "Missing $required in $Root" }
    }
    if (!($hashes.Keys -match '^app\\pixroost-decoder[^\\]*\.jar$')) { throw "Missing decoder JAR in $Root" }
    return $hashes
}

function Test-Activation($Package) {
    $exe = Join-Path $Package.InstallLocation 'Pixroost\Pixroost.exe'
    $aumid = "$($Package.PackageFamilyName)!DecoderQA"
    Start-Process -WindowStyle Hidden -FilePath "$env:SystemRoot\explorer.exe" -ArgumentList "shell:AppsFolder\$aumid"
    $timeout = [Diagnostics.Stopwatch]::StartNew()
    do {
        Start-Sleep -Milliseconds 500
        $window = Get-Process -Name Pixroost -ErrorAction SilentlyContinue |
            Where-Object { $_.Path -eq $exe -and $_.MainWindowHandle -ne 0 } |
            Select-Object -First 1
        if ($window) {
            Write-Host "Activated $aumid with a window (PID $($window.Id))."
            # Retain a handle so ExitCode remains available after the Explorer-launched process exits.
            $null = $window.Handle
            if (!$window.CloseMainWindow()) { throw 'Packaged window rejected the close request.' }
            # With a tray, closing the window leaves the library open. Request a full exit from this installation.
            if (!$window.WaitForExit(3000)) {
                $window.Refresh()
                if ($window.MainWindowHandle -ne 0) { throw 'Packaged window did not hide in the tray.' }
                $command = Start-Process -FilePath $exe -ArgumentList '--quit' -WindowStyle Hidden -PassThru
                if (!$command.WaitForExit(15000) -or $command.ExitCode -ne 0) {
                    throw 'Packaged quit command failed.'
                }
                Write-Host 'Sent --quit after closing the packaged window.'
            }
            if (!$window.WaitForExit(15000) -or $window.ExitCode -ne 0) {
                throw 'Packaged app did not exit cleanly.'
            }
            return
        }
    } while ($timeout.Elapsed.TotalSeconds -lt 60)
    throw "No window from $exe after activation of $aumid."
}

function Test-Registration([string]$Name, [string]$Path) {
    $server = (Get-CimInstance Win32_OperatingSystem).ProductType -ne 1
    $add = Get-Command Add-AppxPackage -ErrorAction SilentlyContinue
    if (!$add -or !$add.Parameters.ContainsKey('AllowUnsigned')) {
        if (!$server) { throw 'Add-AppxPackage -AllowUnsigned unavailable.' }
        Write-Host '::warning::Windows Server lacks Add-AppxPackage -AllowUnsigned. Install and launch NOT verified.'
        return
    }
    if (Get-AppxPackage -Name $Name) { throw "Package already registered: $Name" }
    try {
        try {
            Add-AppxPackage -Path $Path -AllowUnsigned -ErrorAction Stop
        } catch {
            # Unsupported API, blocked by policy, or insufficient privilege on the hosted Server image.
            $reason = $_.Exception.ToString()
            if (!$server -or $reason -notmatch '0x(80070032|80073D01|80070005|80070522|80073CFF)\b') { throw }
            Write-Host '::warning::Hosted Windows Server refused installation. Install and launch NOT verified.'
            Write-Warning $reason
            return
        }
        $installed = Get-AppxPackage -Name $Name
        if (!$installed -or $installed.Name -ne $Name -or $installed.Status -ne 'Ok') {
            throw "Registration missing or unhealthy: $Name"
        }
        Test-Activation $installed
    } finally {
        foreach ($registration in Get-AppxPackage -Name $Name) {
            if ($registration.Name -ceq $Name) {
                Remove-AppxPackage -Package $registration.PackageFullName -ErrorAction Stop
            }
        }
        if (Get-AppxPackage -Name $Name) { throw "Registration still present: $Name" }
    }
}

Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$makeAppx = Find-MakeAppx
$source = (Get-Item -LiteralPath "$PSScriptRoot\..\..\apps\desktop\build\compose\binaries\main\app\Pixroost").FullName
$expected = Get-ImageInventory $source
$name = 'Local.DecoderQA.' + [guid]::NewGuid().ToString('N')
$root = Join-Path $env:RUNNER_TEMP $name
$stage = Join-Path $root 'stage'
$unpacked = Join-Path $root 'unpacked'
$package = Join-Path $root 'qa.msix'
$assets = Join-Path $stage 'Assets'
New-Item -ItemType Directory -Path $root | Out-Null
New-Item -ItemType Directory -Path $stage | Out-Null
New-Item -ItemType Directory -Path $assets | Out-Null
Copy-Item -LiteralPath $source -Destination $stage -Recurse -Force
[xml]$manifest = Get-Content -LiteralPath "$PSScriptRoot\AppxManifest.xml" -Raw
$manifest.Package.Identity.Name = $name
$manifest.Save((Join-Path $stage 'AppxManifest.xml'))
New-Logo "$assets\StoreLogo.png" 50
New-Logo "$assets\Small.png" 44
New-Logo "$assets\Medium.png" 150

& $makeAppx pack /d $stage /p $package /no
if ($LASTEXITCODE -ne 0) { throw "MakeAppx pack failed ($LASTEXITCODE)." }
& $makeAppx unpack /p $package /d $unpacked /no
if ($LASTEXITCODE -ne 0) { throw "MakeAppx unpack failed ($LASTEXITCODE)." }

$image = Join-Path $unpacked 'Pixroost'
$actual = Get-ImageInventory $image
if ($expected.Count -ne $actual.Count) { throw 'QA image file count changed.' }
foreach ($key in $expected.Keys) {
    if ($expected[$key] -ne $actual[$key]) { throw "QA image file missing or changed: $key" }
}
Write-Host "MSIX round trip verified ($($actual.Count) QA files)."
[IO.File]::AppendAllText($env:GITHUB_ENV, "PIXROOST_PACKAGED_IMAGE=$image" + [Environment]::NewLine,
    [Text.UTF8Encoding]::new($false))
Test-Registration $name $package
