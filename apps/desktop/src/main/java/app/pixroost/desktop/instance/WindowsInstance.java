package app.pixroost.desktop.instance;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.nio.charset.StandardCharsets.UTF_16LE;

/** Session-local installer protocol. Only load this class on Windows. */
public final class WindowsInstance implements AutoCloseable {
    private static final int ERROR_ALREADY_EXISTS = 183;
    private static final int ERROR_FILE_NOT_FOUND = 2;
    private static final int EVENT_MODIFY_STATE = 2;
    private static final int SYNCHRONIZE = 0x100000;
    private static final int WAIT_TIMEOUT = 258;
    private static final String LOCAL = "Local\\";
    private static final String QUIT = ".Quit";

    private final MemorySegment mutex;
    private final MemorySegment quit;
    private boolean closed;

    private WindowsInstance(MemorySegment mutex, MemorySegment quit) {
        this.mutex = mutex;
        this.quit = quit;
    }

    /** The handle's lifetime, not mutex ownership by a particular thread, marks the active instance. */
    public static WindowsInstance tryAcquire(String name) throws IOException {
        try (var arena = Arena.ofConfined()) {
            var state = arena.allocate(STATE);
            var mutex = CREATE_MUTEX.open(state, NULL, 0, arena.allocateFrom(LOCAL + name, UTF_16LE));
            if (error(state) == ERROR_ALREADY_EXISTS) {
                closeHandle(mutex);
                return null;
            }
            boolean ready = false;
            try {
                // A manual-reset event remembers requests arriving before Compose starts listening.
                var quit = CREATE_EVENT.open(state, NULL, 1, 0, arena.allocateFrom(LOCAL + name + QUIT, UTF_16LE));
                if (error(state) == ERROR_ALREADY_EXISTS) {
                    closeHandle(quit);
                    throw new IOException("Unexpected existing quit event");
                }
                ready = true;
                return new WindowsInstance(mutex, quit);
            } finally {
                if (!ready) closeHandle(mutex);
            }
        }
    }

    /** False means absent. A process starting up with no event yet is a retryable error. */
    public static boolean requestQuit(String name) throws IOException {
        try (var target = openForQuit(name); var arena = Arena.ofConfined()) {
            if (target == null) return false;
            var state = arena.allocate(STATE);
            if ((int) SET_EVENT.call(state, target.quit) == 0) throw SET_EVENT.failure(state);
            return true;
        }
    }

    // Pin the mutex before opening the event. Even if the owner exits immediately after SetEvent,
    // a new owner cannot acquire the name until this sender has released the old event.
    static WindowsInstance openForQuit(String name) throws IOException {
        try (var arena = Arena.ofConfined()) {
            var state = arena.allocate(STATE);
            var mutex = (MemorySegment) OPEN_MUTEX.call(state, SYNCHRONIZE, 0,
                    arena.allocateFrom(LOCAL + name, UTF_16LE));
            if (mutex.equals(NULL)) {
                if (error(state) == ERROR_FILE_NOT_FOUND) return null;
                throw OPEN_MUTEX.failure(state);
            }
            boolean ready = false;
            try {
                var event = OPEN_EVENT.open(state, EVENT_MODIFY_STATE, 0,
                        arena.allocateFrom(LOCAL + name + QUIT, UTF_16LE));
                ready = true;
                return new WindowsInstance(mutex, event);
            } finally {
                if (!ready) closeHandle(mutex);
            }
        }
    }

    public synchronized boolean awaitQuit(int timeoutMillis) throws IOException {
        if (closed) throw new IllegalStateException("Instance closed");
        if (timeoutMillis < 0) throw new IllegalArgumentException("Expected a bounded wait");
        try (var arena = Arena.ofConfined()) {
            var state = arena.allocate(STATE);
            return switch ((int) WAIT.call(state, quit, timeoutMillis)) {
                case 0 -> true;
                case WAIT_TIMEOUT -> false;
                default -> throw WAIT.failure(state);
            };
        }
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        try {
            closeHandle(quit);
        } finally {
            closeHandle(mutex);
        }
    }

    private static void closeHandle(MemorySegment handle) throws IOException {
        try (var arena = Arena.ofConfined()) {
            var state = arena.allocate(STATE);
            if ((int) CLOSE.call(state, handle) == 0) throw CLOSE.failure(state);
        }
    }

    private static final SymbolLookup KERNEL = SymbolLookup.libraryLookup("kernel32.dll", Arena.global());
    private static final MemoryLayout STATE = Linker.Option.captureStateLayout();
    private static final long ERROR = STATE.byteOffset(MemoryLayout.PathElement.groupElement("GetLastError"));
    private static final Call CREATE_MUTEX = bind("CreateMutexW", ADDRESS, ADDRESS, JAVA_INT, ADDRESS);
    private static final Call OPEN_MUTEX = bind("OpenMutexW", ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
    private static final Call CREATE_EVENT = bind("CreateEventW", ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
    private static final Call OPEN_EVENT = bind("OpenEventW", ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
    private static final Call SET_EVENT = bind("SetEvent", JAVA_INT, ADDRESS);
    private static final Call WAIT = bind("WaitForSingleObject", JAVA_INT, ADDRESS, JAVA_INT);
    private static final Call CLOSE = bind("CloseHandle", JAVA_INT, ADDRESS);

    private static int error(MemorySegment state) {
        return state.get(JAVA_INT, ERROR);
    }

    private static Call bind(String name, MemoryLayout result, MemoryLayout... args) {
        var handle = Linker.nativeLinker().downcallHandle(KERNEL.findOrThrow(name), FunctionDescriptor.of(result, args),
                Linker.Option.captureCallState("GetLastError"));
        return new Call(name, handle.asSpreader(Object[].class, args.length));
    }

    private record Call(String name, MethodHandle handle) {
        Object call(MemorySegment state, Object... args) {
            try {
                return handle.invoke(state, args);
            } catch (RuntimeException | Error failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new AssertionError(failure);
            }
        }

        MemorySegment open(MemorySegment state, Object... args) throws IOException {
            var result = (MemorySegment) call(state, args);
            if (result.equals(NULL)) throw failure(state);
            return result;
        }

        IOException failure(MemorySegment state) {
            return new IOException(name + " failed (Win32 " + error(state) + ")");
        }
    }
}
