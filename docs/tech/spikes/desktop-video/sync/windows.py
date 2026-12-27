"""One-shot LPAC launcher for the Windows x64 decoder experiment (CPython 3.11+)."""

import _winapi as win
import ctypes as c
import msvcrt
import os
import re
import stat
import subprocess
import sys
import time
import uuid
from contextlib import ExitStack
from ctypes.wintypes import BOOL, DWORD, HANDLE, LPCWSTR, LPWSTR, WORD
from pathlib import Path

_PTR = c.c_void_p
_SIZE = c.c_size_t
_KERNEL = c.WinDLL("kernel32", use_last_error=True)
_USER = c.WinDLL("userenv", use_last_error=True)
_ADV = c.WinDLL("advapi32", use_last_error=True)
_SECURITY = c.WinDLL("api-ms-win-security-base-l1-2-2.dll", use_last_error=True)
_SYSTEM = Path(os.environ["SystemRoot"]) / "System32"

_SECURITY_CAPABILITIES = 0x20009
_ALL_APPLICATION_PACKAGES_POLICY = 0x2000F
_HANDLE_LIST = 0x20002
_JOB_LIST = 0x2000D
_JOB_OBJECT_EXTENDED_LIMIT_INFORMATION = 9
_JOB_OBJECT_LIMIT_ACTIVE_PROCESS = 0x8
_JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE = 0x2000
_EXTENDED_STARTUPINFO_PRESENT = 0x80000
_CREATE_UNICODE_ENVIRONMENT = 0x400
_TIMEOUT = 60


class _SidAndAttributes(c.Structure):
    _fields_ = [("sid", _PTR), ("attributes", DWORD)]


class _Capabilities(c.Structure):
    _fields_ = [("app", _PTR), ("entries", c.POINTER(_SidAndAttributes)), ("count", DWORD), ("reserved", DWORD)]


class _StartupInfoEx(c.Structure):
    _fields_ = [
        ("cb", DWORD), ("reserved", LPWSTR), ("desktop", LPWSTR), ("title", LPWSTR),
        ("x", DWORD), ("y", DWORD), ("width", DWORD), ("height", DWORD),
        ("charsX", DWORD), ("charsY", DWORD), ("fill", DWORD), ("flags", DWORD),
        ("show", WORD), ("reservedSize", WORD), ("reservedData", _PTR),
        ("stdin", HANDLE), ("stdout", HANDLE), ("stderr", HANDLE), ("attributes", _PTR),
    ]


class _ProcessInfo(c.Structure):
    _fields_ = [("process", HANDLE), ("thread", HANDLE), ("pid", DWORD), ("tid", DWORD)]


class _BasicLimitInformation(c.Structure):
    _fields_ = [
        ("processTime", c.c_longlong), ("jobTime", c.c_longlong), ("flags", DWORD),
        ("minWorkingSet", _SIZE), ("maxWorkingSet", _SIZE), ("activeProcessLimit", DWORD),
        ("affinity", _SIZE), ("priorityClass", DWORD), ("schedulingClass", DWORD),
    ]


class _ExtendedLimitInformation(c.Structure):
    _fields_ = [
        ("basic", _BasicLimitInformation), ("ioCounters", c.c_ulonglong * 6),
        ("processMemory", _SIZE), ("jobMemory", _SIZE), ("peakProcessMemory", _SIZE), ("peakJobMemory", _SIZE),
    ]


def _api(function, result, *args):
    function.restype = result
    function.argtypes = args
    return function


def _check(ok):
    if not ok:
        raise c.WinError(c.get_last_error())


def _check_profile(status):
    if status:
        raise RuntimeError(f"LPAC profile operation failed (HRESULT {status & 0xFFFFFFFF:#x})")


def _profile(stack):
    name = "Pixroost.Probe." + uuid.uuid4().hex
    sid = _PTR()
    create = _api(_USER.CreateAppContainerProfile, c.c_long, LPCWSTR, LPCWSTR, LPCWSTR, _PTR, DWORD, _PTR)
    delete = _api(_USER.DeleteAppContainerProfile, c.c_long, LPCWSTR)
    free = _api(_ADV.FreeSid, _PTR, _PTR)
    _check_profile(create(name, name, name, None, 0, c.byref(sid)))
    stack.callback(lambda: _check_profile(delete(name)))
    stack.callback(free, sid)
    return sid


def _capabilities(stack, sid):
    derive = _api(_SECURITY.DeriveCapabilitySidsFromName, BOOL, LPCWSTR, _PTR, _PTR, _PTR, _PTR)
    free = _api(_KERNEL.LocalFree, _PTR, _PTR)
    groups, caps = c.POINTER(_PTR)(), c.POINTER(_PTR)()
    ng, nc = DWORD(), DWORD()
    _check(derive("registryRead", c.byref(groups), c.byref(ng), c.byref(caps), c.byref(nc)))
    for array, count in ((groups, ng.value), (caps, nc.value)):
        stack.callback(free, array)
        for index in range(count):
            stack.callback(free, array[index])
    if not nc.value:
        raise RuntimeError("Missing registryRead capability")
    enabled = 4  # SE_GROUP_ENABLED
    entries = (_SidAndAttributes * nc.value)(*(_SidAndAttributes(p, enabled) for p in caps[:nc.value]))
    return _Capabilities(sid, entries, nc.value, 0)


def _validate(path):
    info = path.lstat()
    if info.st_file_attributes & stat.FILE_ATTRIBUTE_REPARSE_POINT:
        raise ValueError("Reparse point in probe workspace")
    if not stat.S_ISDIR(info.st_mode) and (not stat.S_ISREG(info.st_mode) or info.st_nlink != 1):
        raise ValueError("Expected private regular files")


def _validate_tree(root, folder, jdk):
    # The caller owns a private, quiescent workspace for the duration of this run.
    if root not in folder.parents or ".." in folder.parts or folder.parts[:len(root.parts)] != root.parts:
        raise ValueError("Expected a strict workspace descendant")
    current = root
    for part in folder.relative_to(root).parts:
        if part.endswith((" ", ".")) or any(char in part for char in ":*?"):
            raise ValueError("Ambiguous workspace path")
        current /= part
        _validate(current)
    target = folder.resolve(strict=True)
    if not folder.is_dir() or root.resolve(strict=True) not in target.parents:
        raise ValueError("Invalid probe directory")
    if target.is_relative_to(jdk) or jdk.is_relative_to(target):
        raise ValueError("Probe directory overlaps the JDK")
    pending = [folder]
    while pending:
        for entry in pending.pop().iterdir():
            _validate(entry)
            if entry.is_dir():
                pending.append(entry)


def _acl(folder, operation, trustee):
    # Explicit ACEs also cover existing files with inheritance disabled.
    result = subprocess.run(
        [_SYSTEM / "icacls.exe", folder, operation, trustee, "/T", "/L", "/Q"],
        stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        timeout=_TIMEOUT,
    )
    if result.returncode:
        raise RuntimeError(f"Probe ACL {operation} failed ({result.returncode})")


def _grant(stack, sid, folders):
    convert = _api(_ADV.ConvertSidToStringSidW, BOOL, _PTR, _PTR)
    value = LPWSTR()
    _check(convert(sid, c.byref(value)))
    try:
        trustee = "*" + value.value
    finally:
        _api(_KERNEL.LocalFree, _PTR, _PTR)(value)
    for folder in folders:
        stack.callback(_acl, folder, "/remove:g", trustee)
        _acl(folder, "/grant", trustee + ":(RX)")


def _environment(java, vlc):
    root = str(_SYSTEM.parent)
    values = {
        "TEMP": os.environ["TEMP"],
        "TMP": os.environ["TMP"],
        "USERPROFILE": os.environ["USERPROFILE"],
        "LOCALAPPDATA": os.environ["LOCALAPPDATA"],
        "APPDATA": os.environ["APPDATA"],
        "JAVA_HOME": str(java.parent.parent),
        "PATH": os.pathsep.join(map(str, (vlc, java.parent, java.parent / "server", _SYSTEM))),
        "SYSTEMROOT": root,
        "WINDIR": root,
    }
    return c.create_unicode_buffer("\0".join(f"{key}={value}" for key, value in sorted(values.items())) + "\0")


def _duplicate(stack, fd):
    owner = win.GetCurrentProcess()
    handle = win.DuplicateHandle(owner, msvcrt.get_osfhandle(fd), owner, 0, True, win.DUPLICATE_SAME_ACCESS)
    stack.callback(win.CloseHandle, handle)
    return handle


def _decoder_job(lifetime):
    create = _api(_KERNEL.CreateJobObjectW, HANDLE, _PTR, LPCWSTR)
    configure = _api(_KERNEL.SetInformationJobObject, BOOL, HANDLE, c.c_int, _PTR, DWORD)
    job = create(None, None)
    _check(job)
    lifetime.callback(win.CloseHandle, job)
    limits = _ExtendedLimitInformation()
    limits.basic.flags = _JOB_OBJECT_LIMIT_ACTIVE_PROCESS | _JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
    limits.basic.activeProcessLimit = 1
    _check(configure(job, _JOB_OBJECT_EXTENDED_LIMIT_INFORMATION, c.byref(limits), c.sizeof(limits)))
    return job


def _launch(stack, java, args, env, sid, handles, job, info):
    init = _api(_KERNEL.InitializeProcThreadAttributeList, BOOL, _PTR, DWORD, DWORD, _PTR)
    update = _api(_KERNEL.UpdateProcThreadAttribute, BOOL, _PTR, DWORD, _SIZE, _PTR, _SIZE, _PTR, _PTR)
    delete = _api(_KERNEL.DeleteProcThreadAttributeList, None, _PTR)
    create = _api(_KERNEL.CreateProcessW, BOOL, LPCWSTR, LPWSTR, _PTR, _PTR, BOOL, DWORD, _PTR, LPCWSTR, _PTR, _PTR)
    attributes = {
        _SECURITY_CAPABILITIES: _capabilities(stack, sid),
        _ALL_APPLICATION_PACKAGES_POLICY: DWORD(1),  # PROCESS_CREATION_ALL_APPLICATION_PACKAGES_OPT_OUT
        _HANDLE_LIST: (HANDLE * len(handles))(*handles),
        # Assign as part of CreateProcessW. Never retry without the job.
        _JOB_LIST: (HANDLE * 1)(job),
    }
    size = _SIZE()
    init(None, len(attributes), 0, c.byref(size))
    buffer = c.create_string_buffer(size.value)
    _check(init(buffer, len(attributes), 0, c.byref(size)))
    try:
        for key, value in attributes.items():
            _check(update(buffer, 0, key, c.byref(value), c.sizeof(value), None, None))
        start = _StartupInfoEx(
            cb=c.sizeof(_StartupInfoEx), flags=subprocess.STARTF_USESTDHANDLES,
            stdin=handles[0], stdout=handles[1], stderr=handles[2], attributes=c.addressof(buffer),
        )
        flags = subprocess.CREATE_NO_WINDOW | _EXTENDED_STARTUPINFO_PRESENT | _CREATE_UNICODE_ENVIRONMENT
        command = c.create_unicode_buffer(subprocess.list2cmdline([java, *args]))
        _check(create(str(java), command, None, None, True, flags, env, str(_SYSTEM), c.byref(start), c.byref(info)))
    finally:
        delete(buffer)


def _finish(info):
    if not info.process:
        return
    try:
        if win.WaitForSingleObject(info.process, 5000) == win.WAIT_TIMEOUT:
            raise TimeoutError("Decoder termination timed out")
    finally:
        win.CloseHandle(info.process)


def _cpu_seconds(process):
    times = (c.c_uint64 * 4)()
    get_times = _api(_KERNEL.GetProcessTimes, BOOL, HANDLE, _PTR, _PTR, _PTR, _PTR)
    _check(get_times(process, *(c.byref(times, i * 8) for i in range(4))))
    return (times[2] + times[3]) / 10_000_000


def _report(prefix, total):
    seen = set()
    for line in prefix.splitlines(keepends=True):
        if not line.endswith(b"\n"):
            continue
        message = bytes(line.rstrip(b"\r\n"))
        if message == b"Outside read, app write and IPv4 TCP socket denied":
            key = "isolation"
        elif re.fullmatch(rb"libVLC 3\.\d{1,5}\.\d{1,5}", message):
            key = "version"
        else:
            continue
        if key not in seen:
            print(message.decode("ascii"), file=sys.stderr)
            seen.add(key)
            total -= len(line)
    if total:
        print(f"LPAC decoder stderr: {total} bytes suppressed", file=sys.stderr)


def _wait(process, reader, deadline):
    # Only this thread reads. Never wait for EOF or relay untrusted paths from JVM/VLC.
    handle = msvcrt.get_osfhandle(reader)
    prefix = bytearray()
    total = 0
    done = False
    while True:
        if time.monotonic() >= deadline:
            raise TimeoutError("LPAC decoder timed out")
        try:
            available, _ = win.PeekNamedPipe(handle, 0)
        except BrokenPipeError:
            available = 0
        if available:
            chunk = os.read(reader, min(available, 65536))
            total += len(chunk)
            prefix.extend(chunk[:4096 - len(prefix)])
        elif done:
            break
        done = win.WaitForSingleObject(process, 0 if available else 10) == win.WAIT_OBJECT_0
    code = win.GetExitCodeProcess(process)
    if code:
        _report(prefix, total)
        raise RuntimeError(f"LPAC decoder exited with {code:#x}")
    return prefix, total


def run(
    java: Path, classes: Path, vlc: Path, outside: Path, size: int, parent: subprocess.Popen, full_hd: bool,
) -> None:
    """Connect the decoder to an existing pipe provider. The caller owns provider cleanup."""
    if c.sizeof(_PTR) != 8 or parent.stdin is None or parent.stdout is None:
        raise ValueError("Expected 64-bit Python and a provider with both pipes")
    if not java.is_absolute() or not java.is_file() or java.name.lower() != "java.exe":
        raise ValueError("Expected an absolute java.exe path")
    classes, vlc, outside = classes.absolute(), vlc.absolute(), outside.absolute()
    root = outside.parent
    if ".." in root.parts or not outside.is_file() or root == root.parent:
        raise ValueError("Invalid workspace fixture")
    _validate(root)
    _validate(outside)
    jdk = java.resolve(strict=True).parent.parent
    for folder in (classes, vlc):
        _validate_tree(root, folder, jdk)
    dll = vlc / "libvlc.dll"
    if not dll.is_file() or any(";" in str(path) for path in (classes, vlc, java)):
        raise ValueError("Invalid decoder paths")

    args = [
        "-XX:-UsePerfData", "--enable-native-access=ALL-UNNAMED", "-cp", classes,
        "DecoderProbe", dll, outside, str(size),
        "hd" if full_hd else "small",
    ]
    with ExitStack() as lifetime:
        sid = _profile(lifetime)
        _grant(lifetime, sid, (classes, vlc))
        with ExitStack() as startup:
            reader, writer = os.pipe()
            lifetime.callback(os.close, reader)
            startup.callback(os.close, writer)
            handles = [_duplicate(startup, fd) for fd in (parent.stdout.fileno(), parent.stdin.fileno(), writer)]
            info = _ProcessInfo()
            # LIFO: close the sole job handle before waiting for exit and removing the profile.
            lifetime.callback(_finish, info)
            job = _decoder_job(lifetime)
            startup.callback(lambda: win.CloseHandle(info.thread) if info.thread else None)
            _launch(startup, java, args, _environment(java, vlc), sid, handles, job, info)
            startup.callback(parent.stdout.close)
            startup.callback(parent.stdin.close)
            deadline = time.monotonic() + _TIMEOUT
        diagnostics = _wait(info.process, reader, deadline)
        try:
            code = parent.wait(timeout=max(0, deadline - time.monotonic()))
        except subprocess.TimeoutExpired:
            raise TimeoutError("Provider timed out") from None
        _report(*diagnostics)
        if code:
            raise RuntimeError(f"Provider exited with {code}")
        print(f"decoder_cpu_s={_cpu_seconds(info.process):.3f} parent_cpu_s={_cpu_seconds(parent._handle):.3f}",
              file=sys.stderr)
