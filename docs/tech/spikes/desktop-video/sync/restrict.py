"""Install an additional no-socket policy before starting the Linux test JVM."""
import ctypes as c
import errno
import os
import sys

lib = c.CDLL("libseccomp.so.2")
lib.seccomp_init.argtypes = [c.c_uint]
lib.seccomp_init.restype = c.c_void_p
lib.seccomp_rule_add.argtypes = [c.c_void_p, c.c_uint, c.c_int, c.c_uint]
lib.seccomp_syscall_resolve_name.argtypes = [c.c_char_p]
lib.seccomp_load.argtypes = [c.c_void_p]
lib.seccomp_release.argtypes = [c.c_void_p]
allow = 0x7fff0000
deny = 0x00050000 | errno.EPERM
policy = lib.seccomp_init(allow)
if not policy:
    raise RuntimeError("Cannot create filter")
try:
    for call in (b"socket", b"connect", b"bind", b"listen", b"accept", b"accept4",
                 b"io_uring_setup", b"io_uring_enter", b"io_uring_register"):
        number = lib.seccomp_syscall_resolve_name(call)
        if number < 0 or lib.seccomp_rule_add(policy, deny, number, 0):
            raise RuntimeError("Failed to add restriction")
    if lib.seccomp_load(policy):
        raise RuntimeError("Failed to activate restriction")
finally:
    lib.seccomp_release(policy)

os.execve("/usr/bin/java", [
    "java", "-XX:-UsePerfData", "-XX:ActiveProcessorCount=2", "-Xmx192m",
    "--enable-native-access=ALL-UNNAMED", "-cp", "/app", "DecoderProbe",
    "/usr/lib/x86_64-linux-gnu/libvlc.so.5", *sys.argv[1:],
], {"HOME": "/tmp", "LANG": "C.UTF-8"})
