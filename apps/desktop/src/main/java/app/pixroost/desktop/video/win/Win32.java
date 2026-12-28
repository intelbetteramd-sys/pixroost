package app.pixroost.desktop.video.win;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

import static app.pixroost.desktop.video.win.Win32Constants.SYSTEM_PATH_CHARS;
import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_CHAR;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.nio.charset.StandardCharsets.UTF_16LE;

final class Win32 {
    private Win32() {}

    private static final Linker LINKER = Linker.nativeLinker();
    private static final SymbolLookup KERNEL = SymbolLookup.libraryLookup("kernel32.dll", Arena.global());
    private static final MemoryLayout STATE = Linker.Option.captureStateLayout();
    private static final long ERROR = STATE.byteOffset(MemoryLayout.PathElement.groupElement("GetLastError"));

    static final Path SYSTEM = systemDirectory();
    private static final SymbolLookup USERENV = systemLibrary("userenv.dll");
    private static final SymbolLookup ADVAPI = systemLibrary("advapi32.dll");
    private static final SymbolLookup SECURITY =
            SymbolLookup.libraryLookup("api-ms-win-security-base-l1-2-2.dll", Arena.global());

    static final Call CREATE_PROFILE = bind(USERENV, "CreateAppContainerProfile",
            JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS);
    static final Call DELETE_PROFILE = bind(USERENV, "DeleteAppContainerProfile", JAVA_INT, ADDRESS);
    static final Call FREE_SID = bind(ADVAPI, "FreeSid", ADDRESS, ADDRESS);
    static final Call DERIVE_CAPS = bind(SECURITY, "DeriveCapabilitySidsFromName",
            JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS);
    static final Call LOCAL_FREE = kernel("LocalFree", ADDRESS, ADDRESS);
    static final Call CREATE_JOB = kernel("CreateJobObjectW", ADDRESS, ADDRESS, ADDRESS);
    static final Call SET_LIMITS = kernel("SetInformationJobObject", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT);
    static final Call INIT = kernel("InitializeProcThreadAttributeList", JAVA_INT,
            ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
    static final Call UPDATE = kernel("UpdateProcThreadAttribute", JAVA_INT,
            ADDRESS, JAVA_INT, JAVA_LONG, ADDRESS, JAVA_LONG, ADDRESS, ADDRESS);
    static final Call DELETE = kernel("DeleteProcThreadAttributeList", null, ADDRESS);
    static final Call CREATE = kernel("CreateProcessW", JAVA_INT,
            ADDRESS, ADDRESS, ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS);
    static final Call RESUME = kernel("ResumeThread", JAVA_INT, ADDRESS);
    static final Call WAIT = kernel("WaitForSingleObject", JAVA_INT, ADDRESS, JAVA_INT);
    static final Call CLOSE = kernel("CloseHandle", JAVA_INT, ADDRESS);
    static final Call PIPE = kernel("CreatePipe", JAVA_INT, ADDRESS, ADDRESS, ADDRESS, JAVA_INT);
    static final Call INHERIT = kernel("SetHandleInformation", JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT);
    static final Call READ = kernel("ReadFile", JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS);
    static final Call WRITE = kernel("WriteFile", JAVA_INT, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS);

    private static Path systemDirectory() {
        try (var arena = Arena.ofConfined()) {
            var path = arena.allocate(JAVA_CHAR, SYSTEM_PATH_CHARS);
            int length = (int) kernel("GetSystemDirectoryW", JAVA_INT, ADDRESS, JAVA_INT)
                    .invoke(path, SYSTEM_PATH_CHARS);
            if (length <= 0 || length >= SYSTEM_PATH_CHARS) {
                throw new IllegalStateException("Cannot locate System32");
            }
            return Path.of(path.getString(0, UTF_16LE));
        }
    }

    private static SymbolLookup systemLibrary(String dll) {
        return SymbolLookup.libraryLookup(SYSTEM.resolve(dll), Arena.global());
    }

    private static Call kernel(String name, MemoryLayout result, MemoryLayout... args) {
        return bind(KERNEL, name, result, args);
    }

    private static Call bind(SymbolLookup library, String name, MemoryLayout result, MemoryLayout... args) {
        var descriptor = result == null ? FunctionDescriptor.ofVoid(args) : FunctionDescriptor.of(result, args);
        var handle = LINKER.downcallHandle(library.findOrThrow(name), descriptor,
                Linker.Option.captureCallState("GetLastError"));
        return new Call(name, handle.asSpreader(Object[].class, args.length));
    }

    static MemorySegment state(Arena arena) {
        return arena.allocate(STATE);
    }

    static int error(MemorySegment state) {
        return state.get(JAVA_INT, ERROR);
    }

    static void close(MemorySegment handle) {
        if (!handle.equals(NULL)) CLOSE.invoke(handle);
    }

    record Call(String name, MethodHandle handle) {
        Object call(MemorySegment state, Object... args) {
            try {
                return handle.invoke(state, args);
            } catch (RuntimeException | Error failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new AssertionError(failure);
            }
        }

        Object invoke(Object... args) {
            try (var arena = Arena.ofConfined()) {
                return call(state(arena), args);
            }
        }

        void check(MemorySegment state, Object... args) throws IOException {
            if ((int) call(state, args) == 0) throw failure(state);
        }

        IOException failure(MemorySegment state) {
            return new IOException(name + " failed (Win32 " + error(state) + ")");
        }
    }
}
