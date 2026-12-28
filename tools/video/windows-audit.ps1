# One disposable VM, one fresh directory. Always call Stop in the test's finally block.
# CI fallback (if: always()): -Action Cleanup with PIXROOST_TRACE_DIRECTORY set to that same directory.
param([string]$Action, [string]$Directory)

$ErrorActionPreference = 'Stop'
$WarningPreference = 'SilentlyContinue'
$ProgressPreference = 'SilentlyContinue'
Set-StrictMode -Version Latest

if ($env:GITHUB_ACTIONS -ne 'true' -or $env:PIXROOST_RUNNER -ne 'github-hosted' -or
    $env:RUNNER_OS -ne 'Windows' -or $env:RUNNER_ARCH -ne 'X64' -or
    $env:ImageOS -notin @('win25', 'win25-vs2026') -or !$env:RUNNER_TEMP -or !$env:GITHUB_ENV -or
    $PSVersionTable.PSEdition -ne 'Desktop' -or ![Environment]::Is64BitProcess -or
    $Action -notin @('Start', 'Stop', 'Cleanup')) {
    Write-Output 'windows-audit status=infra stage=guard'
    exit 2
}

function Initialize-TraceControl {
    # Windows PowerShell 5.1 / .NET Framework. Keep unsigned fields and handles in native-width types.
    Add-Type -WarningAction Stop -TypeDefinition @'
using System;
using System.Runtime.InteropServices;

public static class PixroostTraceControl
{
    const uint Query = 0, Stop = 1, MoreData = 234, InstanceNotFound = 4201;
    const int StringBytes = 1025 * sizeof(char);

    [StructLayout(LayoutKind.Sequential)]
    public struct WNODE_HEADER
    {
        public uint BufferSize, ProviderId;
        public ulong HistoricalContext, TimeStamp;
        public Guid Guid;
        public uint ClientContext, Flags;
    }

    [StructLayout(LayoutKind.Sequential)]
    public struct EVENT_TRACE_PROPERTIES
    {
        public WNODE_HEADER Wnode;
        public uint BufferSize, MinimumBuffers, MaximumBuffers, MaximumFileSize;
        public uint LogFileMode, FlushTimer, EnableFlags, AgeLimit;
        public uint NumberOfBuffers, FreeBuffers, EventsLost, BuffersWritten, LogBuffersLost, RealTimeBuffersLost;
        public IntPtr LoggerThreadId;
        public uint LogFileNameOffset, LoggerNameOffset;
    }

    [DllImport("advapi32.dll", CharSet = CharSet.Unicode, ExactSpelling = true)]
    static extern uint ControlTraceW(ulong handle, string name, IntPtr properties, uint control);

    static readonly int HeaderSize = Marshal.SizeOf(typeof(EVENT_TRACE_PROPERTIES));
    static readonly int TotalSize = HeaderSize + 2 * StringBytes;

    static void Prepare(IntPtr buffer, Guid id)
    {
        Marshal.Copy(new byte[TotalSize], 0, buffer, TotalSize);
        var properties = new EVENT_TRACE_PROPERTIES();
        properties.Wnode.BufferSize = (uint)TotalSize;
        properties.Wnode.Guid = id;
        properties.LoggerNameOffset = (uint)HeaderSize;
        properties.LogFileNameOffset = (uint)(HeaderSize + StringBytes);
        // A missing write to an output counter must not look like zero losses.
        properties.EventsLost = properties.LogBuffersLost = properties.RealTimeBuffersLost = uint.MaxValue;
        Marshal.StructureToPtr(properties, buffer, false);
    }

    static string ReadName(IntPtr buffer, uint offset)
    {
        if (offset < HeaderSize || offset >= TotalSize || offset % 2 != 0)
            throw new InvalidOperationException();
        var value = Marshal.PtrToStringUni(IntPtr.Add(buffer, (int)offset), (TotalSize - (int)offset) / 2);
        int end = value.IndexOf('\0');
        if (end <= 0) throw new InvalidOperationException();
        return value.Substring(0, end);
    }

    // False means no usable final statistics. Exceptions leave the marker intact for CI cleanup.
    public static bool StopOwned(string name, string path)
    {
        IntPtr buffer = Marshal.AllocHGlobal(TotalSize);
        try
        {
            Prepare(buffer, Guid.Empty);
            uint result = ControlTraceW(0, name, buffer, Query);
            if (result == InstanceNotFound) return false;
            if (result != 0) throw new InvalidOperationException();

            var current = (EVENT_TRACE_PROPERTIES)Marshal.PtrToStructure(buffer, typeof(EVENT_TRACE_PROPERTIES));
            string file = ReadName(buffer, current.LogFileNameOffset);
            if (file.StartsWith(@"\\?\", StringComparison.Ordinal) ||
                file.StartsWith(@"\??\", StringComparison.Ordinal))
                file = file.Substring(4);
            ulong handle = current.Wnode.HistoricalContext;
            string logger = ReadName(buffer, current.LoggerNameOffset);
            if (handle == 0 || !String.Equals(name, logger, StringComparison.Ordinal) ||
                !String.Equals(path, file, StringComparison.OrdinalIgnoreCase))
                throw new InvalidOperationException();

            Prepare(buffer, current.Wnode.Guid);
            result = ControlTraceW(handle, null, buffer, Stop);
            // ERROR_MORE_DATA on STOP means ETW stopped but could not return complete properties.
            if (result == MoreData || result == InstanceNotFound) return false;
            if (result != 0) throw new InvalidOperationException();
            var final = (EVENT_TRACE_PROPERTIES)Marshal.PtrToStructure(buffer, typeof(EVENT_TRACE_PROPERTIES));
            return final.BuffersWritten > 0 && final.EventsLost == 0 && final.LogBuffersLost == 0
                && final.RealTimeBuffersLost == 0;
        }
        finally { Marshal.FreeHGlobal(buffer); }
    }
}
'@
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

function Test-MissingEntry([string]$Path) {
    try { $null = [IO.File]::GetAttributes($Path) }
    catch [IO.FileNotFoundException], [IO.DirectoryNotFoundException] { return $true }
    return $false
}

function Read-AuditTrace([string]$Path, [uint32]$Worker) {
    $counts = [ordered]@{ vlc = 0; media = 0; srt = 0; covers = 0; tcp = 0; udp = 0 }
    # Read forward without formatting messages or emitting provider warnings.
    $reader = [System.Diagnostics.Eventing.Reader.EventLogReader]::new(
        $Path, [System.Diagnostics.Eventing.Reader.PathType]::FilePath)
    try {
        while ($null -ne ($eventRecord = $reader.ReadEvent())) {
            try {
                $exception = $eventRecord.PSObject.Properties['Exception']
                if ($null -ne $exception -and $null -ne $exception.Value) { throw 'event' }
                if ($eventRecord.ProviderId -eq $fileProvider -and $eventRecord.Id -eq 12 -and
                    $eventRecord.ProcessId -eq $Worker) {
                    # Kernel-File Create records attempts, including opens that may fail.
                    $fields = ([xml]$eventRecord.ToXml()).Event.EventData.Data
                    $names = @($fields | Where-Object { $_.Name -eq 'FileName' })
                    if ($names.Count -ne 1) { throw 'schema' }
                    $name = $names[0].InnerText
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
                    if ($owner.Count -eq 1 -and [uint32]::Parse($owner[0].InnerText) -eq $Worker) {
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
    } finally { $reader.Dispose() }
    return $counts
}

$fileProvider = [guid]'edd08927-9cc4-4e65-b970-c2560fb5c289'
$networkProvider = [guid]'7dd42a49-5329-4832-8dfd-43d979153a88'
$stage = 'directory'
$trace = $null
$needsStop = $false
$owned = $false
$keep = $false
$failed = $false
$complete = $false
try {
    if ($Action -eq 'Cleanup' -and !$Directory) { $Directory = $env:PIXROOST_TRACE_DIRECTORY }
    $root = Assert-LocalPath $env:RUNNER_TEMP
    $folder = Assert-LocalPath $Directory
    if (!$folder.StartsWith("$root\", [StringComparison]::OrdinalIgnoreCase)) { throw 'outside' }
    $current = $folder.Substring(0, 3)
    foreach ($part in $folder.Substring(3).Split('\')) {
        $current = [IO.Path]::Combine($current, $part)
        if ($current -eq $folder -and $Action -eq 'Start') {
            $null = [IO.Directory]::CreateDirectory($current)
        }
        if ($Action -eq 'Cleanup' -and (Test-MissingEntry $current)) {
            Write-Output 'windows-audit status=cleaned'
            exit 0
        }
        if ([IO.File]::GetAttributes($current) -band [IO.FileAttributes]::ReparsePoint) { throw 'link' }
    }

    $marker = [IO.Path]::Combine($folder, 'audit.id')
    if ($Action -eq 'Cleanup' -and (Test-MissingEntry $marker)) {
        Write-Output 'windows-audit status=cleaned'
        exit 0
    }
    $stage = 'control'
    Initialize-TraceControl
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
        $needsStop = $true
        $stage = 'providers'
        # Create only, then IPv4/IPv6 metadata. No process command lines or packet capture.
        $options = @{ SessionName = $session; Level = 5; Confirm = $false }
        $null = Add-EtwTraceProvider @options -Guid ($fileProvider.ToString('B')) -MatchAnyKeyword 0x80
        $null = Add-EtwTraceProvider @options -Guid ($networkProvider.ToString('B')) -MatchAnyKeyword 0x30
        $keep = $true
    } else {
        $stage = 'stop'
        $complete = [PixroostTraceControl]::StopOwned($session, $trace)
        $owned = $true
    }
    if ($Action -eq 'Stop' -and $complete) {
        $stage = 'trace'
        Assert-RegularFile $trace
        $complete = [IO.FileInfo]::new($trace).Length -lt 255MB
    }
    if ($Action -eq 'Stop' -and $complete) {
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
        try {
            if ($needsStop) { $null = [PixroostTraceControl]::StopOwned($session, $trace) }
            if ($trace) { [IO.File]::Delete($trace) }
            [IO.File]::Delete($marker)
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
if ($Action -eq 'Cleanup') {
    Write-Output 'windows-audit status=cleaned'
    exit 0
}
if (!$complete) {
    Write-Output 'windows-audit status=inconclusive stage=stats'
    exit 3
}
$summary = ($counts.Keys | ForEach-Object { "$_=$($counts[$_])" }) -join ' '
if (!$counts.vlc) {
    Write-Output "windows-audit status=inconclusive $summary"
    exit 3
}
Write-Output "windows-audit status=observed $summary"
exit 0
