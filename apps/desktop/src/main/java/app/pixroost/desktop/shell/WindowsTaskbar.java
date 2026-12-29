package app.pixroost.desktop.shell;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.nio.charset.StandardCharsets.UTF_16LE;

/** Windows AWT advertises tray support even while Explorer is absent or restarting. */
public final class WindowsTaskbar {
    private WindowsTaskbar() {}

    private static final SymbolLookup USER = SymbolLookup.libraryLookup("user32.dll", Arena.global());
    private static final MethodHandle SHELL = Linker.nativeLinker().downcallHandle(
            USER.findOrThrow("GetShellWindow"), FunctionDescriptor.of(ADDRESS));
    private static final MethodHandle FIND = Linker.nativeLinker().downcallHandle(
            USER.findOrThrow("FindWindowW"), FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS));
    private static final MemorySegment TASKBAR = Arena.global().allocateFrom("Shell_TrayWnd", UTF_16LE);

    /** A changed taskbar handle invalidates the registration just like a missing one. */
    public static long current() {
        try {
            if (((MemorySegment) SHELL.invokeExact()).address() == 0) return 0;
            return ((MemorySegment) FIND.invokeExact(TASKBAR, MemorySegment.NULL)).address();
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new AssertionError(failure);
        }
    }
}
