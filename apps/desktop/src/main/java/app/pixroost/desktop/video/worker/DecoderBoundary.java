package app.pixroost.desktop.video.worker;

import java.lang.foreign.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import static java.lang.foreign.ValueLayout.*;

/** Invoked before libVLC. The broker supplies a private filesystem/LPAC and a clean environment. */
final class DecoderBoundary {
    private static final Linker LINK = Linker.nativeLinker();

    static void enforce(Path library) throws Throwable {
        if (!library.isAbsolute() || !library.equals(library.normalize()) || ADDRESS.byteSize() != 8)
            throw new IllegalStateException();
        try (var arena = Arena.ofConfined()) {
            if (System.getProperty("os.name").startsWith("Windows")) {
                var kernel = SymbolLookup.libraryLookup("Kernel32.dll", arena);
                var set = LINK.downcallHandle(kernel.find("SetDefaultDllDirectories").orElseThrow(),
                        FunctionDescriptor.of(JAVA_INT, JAVA_INT));
                var add = LINK.downcallHandle(kernel.find("AddDllDirectory").orElseThrow(),
                        FunctionDescriptor.of(ADDRESS, ADDRESS));
                // System32 + explicitly selected directories. Never search the current directory or PATH.
                if ((int)set.invokeExact(0xc00) == 0) throw new IllegalStateException();
                var directory = arena.allocateFrom(library.getParent().toString(), StandardCharsets.UTF_16LE);
                if (((MemorySegment)add.invokeExact(directory)).address() == 0) throw new IllegalStateException();
            } else {
                restrictLinux(arena);
            }
        }
    }

    private static void restrictLinux(Arena arena) throws Throwable {
        // The JVM has already started in a fresh network namespace. Synchronize the filter to ALL JVM threads.
        var sec = SymbolLookup.libraryLookup("/usr/lib/x86_64-linux-gnu/libseccomp.so.2", arena);
        var init = LINK.downcallHandle(sec.find("seccomp_init").orElseThrow(), FunctionDescriptor.of(ADDRESS, JAVA_INT));
        var release = LINK.downcallHandle(sec.find("seccomp_release").orElseThrow(), FunctionDescriptor.ofVoid(ADDRESS));
        var attribute = LINK.downcallHandle(sec.find("seccomp_attr_set").orElseThrow(),
                FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT));
        var resolve = LINK.downcallHandle(sec.find("seccomp_syscall_resolve_name").orElseThrow(),
                FunctionDescriptor.of(JAVA_INT, ADDRESS));
        var deny = LINK.downcallHandle(sec.find("seccomp_rule_add_array").orElseThrow(),
                FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS));
        var load = LINK.downcallHandle(sec.find("seccomp_load").orElseThrow(), FunctionDescriptor.of(JAVA_INT, ADDRESS));
        var policy = (MemorySegment)init.invokeExact(0x7fff0000);
        if (policy.address() == 0) throw new IllegalStateException();
        try {
            // SCMP_FLTATR_CTL_TSYNC. The default CTL_NNP also prevents privilege gain on exec.
            if ((int)attribute.invokeExact(policy, 4, 1) != 0) throw new IllegalStateException();
            for (String syscall : new String[]{"socket", "socketpair", "bind", "listen", "connect", "accept",
                    "accept4", "io_uring_setup", "io_uring_enter", "io_uring_register", "execve", "execveat",
                    "ptrace", "mount", "unshare", "setns"}) {
                int n = (int)resolve.invokeExact(arena.allocateFrom(syscall));
                if (n < 0 || (int)deny.invokeExact(policy, 0x50001, n, 0, MemorySegment.NULL) != 0)
                    throw new IllegalStateException();
            }
            if ((int)load.invokeExact(policy) != 0) throw new IllegalStateException();
        } finally {
            release.invokeExact(policy);
        }
    }

    private DecoderBoundary() {}
}
