# One disposable VM, one fresh directory. Always call Stop in the test's finally block.
param([string]$Action, [string]$Directory)

$ErrorActionPreference = 'Stop'
$WarningPreference = 'SilentlyContinue'
$ProgressPreference = 'SilentlyContinue'
Set-StrictMode -Version Latest

if ($env:GITHUB_ACTIONS -ne 'true' -or $env:PIXROOST_RUNNER -ne 'github-hosted' -or
    $env:RUNNER_OS -ne 'Windows' -or $env:RUNNER_ARCH -ne 'X64' -or
    $env:ImageOS -notin @('win25', 'win25-vs2026') -or !$env:RUNNER_TEMP -or !$env:GITHUB_ENV -or
    $PSVersionTable.PSEdition -ne 'Desktop' -or $Action -notin @('Start', 'Stop')) {
    Write-Output 'windows-audit status=infra stage=guard'
    exit 2
}

function Assert-LocalPath([string]$Path) {
    if ($Path -notmatch '^[a-z]:[\\/][^:*?\[\]]+$' -or
        $Path -match '(^|[\\/])[^\\/]*[. ]([\\/]|$)') { throw 'path' }
    $full = [IO.Path]::GetFullPath($Path).TrimEnd('\')
    $drive = [IO.DriveInfo]::new($full.Substring(0, 3))
    if ($drive.DriveType -ne 'Fixed') { throw 'drive' }
    return $full
}

function Assert-RegularFile([string]$Path) {
    $attributes = [IO.File]::GetAttributes($Path)
    if ($attributes -band ([IO.FileAttributes]::Directory -bor [IO.FileAttributes]::ReparsePoint)) {
        throw 'file'
    }
}

function Read-AuditTrace([string]$Path, [uint32]$Worker) {
    $counts = [ordered]@{ vlc = 0; media = 0; srt = 0; covers = 0; tcp = 0; udp = 0 }
    Get-WinEvent -Path $Path -Oldest -ErrorAction Stop | ForEach-Object {
        $eventRecord = $_
        try {
            if ($eventRecord.ProviderId -eq $fileProvider -and $eventRecord.Id -eq 12 -and
                $eventRecord.ProcessId -eq $Worker) {
                # Kernel-File Create records attempts, including opens that may fail.
                $fields = ([xml]$eventRecord.ToXml()).Event.EventData.Data
                $name = ($fields | Where-Object { $_.Name -eq 'FileName' }).InnerText
                if (!$name) { throw 'schema' }
                switch -Regex ($name) {
                    '(^|[\\/])(libvlc(core)?\.dll|plugins\.dat|[^\\/]+_plugin\.dll)$' { $counts.vlc++ }
                    '\.(mp4|m4v|mov|mkv|avi|webm|ts|m2ts|mp3|aac|flac|wav|ogg|m3u8?|pls)$' { $counts.media++ }
                    '\.srt$' { $counts.srt++ }
                    '\.(jpe?g|png|webp|bmp|gif|avif)$' { $counts.covers++ }
                }
            } elseif ($eventRecord.ProviderId -eq $networkProvider) {
                # Network completion can run on a system thread. Only trust the payload PID.
                $fields = ([xml]$eventRecord.ToXml()).Event.EventData.Data
                $owner = @($fields | Where-Object { $_.Name -eq 'PID' })
                # Failure events 17/49 carry only protocol and failure code.
                if ($owner.Count -ne 1 -and $eventRecord.Id -notin @(17, 49)) { throw 'schema' }
                if ($owner.Count -eq 1 -and [uint32]$owner[0].InnerText -eq $Worker) {
                    switch ($eventRecord.Task) {
                        10 { $counts.tcp++ }
                        11 { $counts.udp++ }
                        default { throw 'schema' }
                    }
                }
            }
        } finally {
            $eventRecord.Dispose()
        }
    }
    return $counts
}

$fileProvider = [guid]'edd08927-9cc4-4e65-b970-c2560fb5c289'
$networkProvider = [guid]'7dd42a49-5329-4832-8dfd-43d979153a88'
$stage = 'directory'
$trace = $null
$active = $false
$owned = $false
$keep = $false
$failed = $false
try {
    $root = Assert-LocalPath $env:RUNNER_TEMP
    $folder = Assert-LocalPath $Directory
    if (!$folder.StartsWith("$root\", [StringComparison]::OrdinalIgnoreCase)) { throw 'outside' }
    $current = $folder.Substring(0, 3)
    foreach ($part in $folder.Substring(3).Split('\')) {
        $current = [IO.Path]::Combine($current, $part)
        if ($current -eq $folder -and $Action -eq 'Start') {
            $null = [IO.Directory]::CreateDirectory($current)
        }
        if ([IO.File]::GetAttributes($current) -band [IO.FileAttributes]::ReparsePoint) { throw 'link' }
    }

    $marker = [IO.Path]::Combine($folder, 'audit.id')
    $stage = 'ownership'
    if ($Action -eq 'Start') {
        if ([IO.Directory]::GetFileSystemEntries($folder).Length) { throw 'occupied' }
        $nonce = [guid]::NewGuid().ToString('N')
        $stream = [IO.File]::Open($marker, 'CreateNew', 'Write', 'None')
        $owned = $true
        try {
            $bytes = [Text.Encoding]::ASCII.GetBytes($nonce)
            $stream.Write($bytes, 0, $bytes.Length)
        } finally { $stream.Dispose() }
    } else {
        Assert-RegularFile $marker
        $nonce = [IO.File]::ReadAllText($marker)
        if ($nonce -cnotmatch '\A[a-f0-9]{32}\z') { throw 'marker' }
        $owned = $true
    }
    # Bind the random session to this directory even if another test copies its marker.
    $sha = [Security.Cryptography.SHA256]::Create()
    try {
        $key = [Text.Encoding]::UTF8.GetBytes($folder.ToUpperInvariant() + $nonce)
        $session = 'PixroostVideo-' + [BitConverter]::ToString($sha.ComputeHash($key)).Replace('-', '')
    } finally { $sha.Dispose() }
    $trace = [IO.Path]::Combine($folder, "$nonce.etl")

    if ($Action -eq 'Start') {
        $stage = 'session'
        $null = New-EtwTraceSession -Name $session -LocalFilePath $trace -LogFileMode 1 -MaximumFileSize 256
        $active = $true
        $stage = 'providers'
        # Create only, then IPv4/IPv6 metadata. No process command lines or packet capture.
        $options = @{ SessionName = $session; Level = 5; Confirm = $false }
        $null = Add-EtwTraceProvider @options -Guid ($fileProvider.ToString('B')) -MatchAnyKeyword 0x80
        $null = Add-EtwTraceProvider @options -Guid ($networkProvider.ToString('B')) -MatchAnyKeyword 0x30
        $keep = $true
    } else {
        $stage = 'stop'
        $active = $true
        $stats = Get-EtwTraceSession -Name $session
        $null = Stop-EtwTraceSession -Name $session -Confirm:$false
        $active = $false
        $stage = 'trace'
        Assert-RegularFile $trace
        if ([IO.FileInfo]::new($trace).Length -ge 255MB) { throw 'limit' }
        foreach ($field in 'EventsLost', 'LogBuffersLost') {
            if ($stats.PSObject.Properties[$field] -and $stats.$field -gt 0) { throw 'loss' }
        }
        $stage = 'pid'
        $pidFile = [IO.Path]::Combine($folder, 'worker.pid')
        Assert-RegularFile $pidFile
        $value = [IO.File]::ReadAllText($pidFile).Trim()
        if ($value -notmatch '\A[1-9][0-9]{0,9}\z') { throw 'pid' }
        $stage = 'decode'
        $counts = Read-AuditTrace $trace ([uint32]$value)
    }
} catch {
    $failed = $true
} finally {
    if ($owned -and !$keep) {
        if ($active) {
            try {
                $null = Stop-EtwTraceSession -Name $session -Confirm:$false
                $active = $false
            }
            catch { $stage = 'cleanup'; $failed = $true }
        }
        try {
            if ($trace) { [IO.File]::Delete($trace) }
            if (!$active) { [IO.File]::Delete($marker) }
        } catch { $stage = 'cleanup'; $failed = $true }
    }
}

if ($failed) {
    Write-Output "windows-audit status=infra stage=$stage"
    exit 2
}
if ($keep) {
    Write-Output 'windows-audit status=started'
    exit 0
}
$summary = ($counts.Keys | ForEach-Object { "$_=$($counts[$_])" }) -join ' '
if (!$counts.vlc) {
    Write-Output "windows-audit status=inconclusive $summary"
    exit 3
}
Write-Output "windows-audit status=observed $summary"
exit 0
