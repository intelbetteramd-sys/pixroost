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

/** Session-local launch and installer protocol. Only load this class on Windows. */
public final class WindowsInstance implements AutoCloseable {
    private static final int ERROR_ALREADY_EXISTS = 183;
    private static final int ERROR_FILE_NOT_FOUND = 2;
    private static final int EVENT_MODIFY_STATE = 2;
    private static final int SYNCHRONIZE = 0x100000;
    private static final int WAIT_TIMEOUT = 258;
    private static final String LOCAL = "Local\\";
    private static final String QUIT = ".Quit";
    private static final String SHOW = ".Show";
    private static final int SHOW_RETRIES = 20;
    private static final int RETRY_MILLIS = 10;

    public enum Signal { QUIT, SHOW, NONE }

    private final MemorySegment mutex;
    private final MemorySegment quit;
    private final MemorySegment show;
    private boolean closed;

    private WindowsInstance(MemorySegment mutex, MemorySegment quit, MemorySegment show) {
        this.mutex = mutex;
        this.quit = quit;
        this.show = show;
    }

    /** The handle's lifetime, not mutex ownership by a particular thread, marks the active instance. */
    public static WindowsInstance tryAcquire(String name) throws IOException {
        return tryAcquire(name, true);
    }

    public static WindowsInstance tryAcquire(String name, boolean activateExisting) throws IOException {
        try (var arena = Arena.ofConfined()) {
            var state = arena.allocate(STATE);
            var mutex = CREATE_MUTEX.open(state, NULL, 0, arena.allocateFrom(LOCAL + name, UTF_16LE));
            if (error(state) == ERROR_ALREADY_EXISTS) {
                // Keep this exact mutex pinned even if the owner exits during delivery.
                try {
                    if (activateExisting) requestShow(arena, state, name);
                } finally {
                    closeHandle(mutex);
                }
                return null;
            }
            try {
                var quit = createEvent(arena, state, name + QUIT, true);
                try {
                    var show = createEvent(arena, state, name + SHOW, false);
                    return new WindowsInstance(mutex, quit, show);
                } catch (IOException | RuntimeException | Error failure) {
                    closeHandle(quit);
                    throw failure;
                }
            } catch (IOException | RuntimeException | Error failure) {
                closeHandle(mutex);
                throw failure;
            }
        }
    }

    private static MemorySegment createEvent(Arena arena, MemorySegment state, String name, boolean manualReset)
            throws IOException {
        var event = CREATE_EVENT.open(state, NULL, manualReset ? 1 : 0, 0, arena.allocateFrom(LOCAL + name, UTF_16LE));
        if (error(state) == ERROR_ALREADY_EXISTS) {
            closeHandle(event);
            throw new IOException("Unexpected existing event: " + name);
        }
        return event;
    }

    // Best effort: a missing event can mean startup, shutdown or an older owner.
    // Never create it on behalf of the owner or fall through to a second application.
    private static void requestShow(Arena arena, MemorySegment state, String name) throws IOException {
        var path = arena.allocateFrom(LOCAL + name + SHOW, UTF_16LE);
        for (int attempt = 0; attempt <= SHOW_RETRIES; attempt++) {
            var event = (MemorySegment) OPEN_EVENT.call(state, EVENT_MODIFY_STATE, 0, path);
            if (!event.equals(NULL)) {
                try {
                    SET_EVENT.call(state, event);
                } finally {
                    closeHandle(event);
                }
                return;
            }
            if (error(state) != ERROR_FILE_NOT_FOUND || attempt == SHOW_RETRIES) return;
            try {
                Thread.sleep(RETRY_MILLIS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** False means absent. A process starting up with no event yet is a retryable error. */
    public static boolean requestQuit(String name) throws IOException {
        try (var target = openForQuit(name); var arena = Arena.ofConfined()) {
            if (target == null) return false;
            var state = arena.allocate(STATE);
            if ((int) SET_EVENT.call(state, target.event) == 0) throw SET_EVENT.failure(state);
            return true;
        }
    }

    // Pin the mutex before opening the event. Even if the owner exits immediately after SetEvent,
    // a new owner cannot acquire the name until this sender has released the old event.
    static QuitSender openForQuit(String name) throws IOException {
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
                return new QuitSender(mutex, event);
            } finally {
                if (!ready) closeHandle(mutex);
            }
        }
    }

    record QuitSender(MemorySegment mutex, MemorySegment event) implements AutoCloseable {
        @Override public void close() throws IOException {
            try {
                closeHandle(event);
            } finally {
                closeHandle(mutex);
            }
        }
    }

    public synchronized Signal awaitSignal(int timeoutMillis) throws IOException {
        if (closed) throw new IllegalStateException("Instance closed");
        if (timeoutMillis < 0) throw new IllegalArgumentException("Expected a bounded wait");
        try (var arena = Arena.ofConfined()) {
            var state = arena.allocate(STATE);
            // Wait-any selects the lowest signalled index. Quit always wins a tie.
            var events = arena.allocate(ADDRESS, 2);
            events.setAtIndex(ADDRESS, 0, quit);
            events.setAtIndex(ADDRESS, 1, show);
            return switch ((int) WAIT.call(state, 2, events, 0, timeoutMillis)) {
                case 0 -> Signal.QUIT;
                case 1 -> Signal.SHOW;
                case WAIT_TIMEOUT -> Signal.NONE;
                default -> throw WAIT.failure(state);
            };
        }
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        try {
            try {
                closeHandle(show);
            } finally {
                closeHandle(quit);
            }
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
    private static final Call WAIT = bind("WaitForMultipleObjects", JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT);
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
