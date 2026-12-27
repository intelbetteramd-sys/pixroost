import java.lang.foreign.*;
import java.nio.file.*;
import static java.lang.foreign.ValueLayout.*;

final class IsolationChecks {
    static void verify(Path library, Path sentinel) throws Throwable {
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        try {
            Files.readAllBytes(sentinel);
            throw new IllegalStateException("Outside read was allowed");
        } catch (NoSuchFileException missing) {
            if (windows) throw missing;
        } catch (AccessDeniedException denied) {
            // Expected on Windows.
        }
        Path writeProbe = windows ? library.resolveSibling("write.probe") : Path.of("/app/write.probe");
        try {
            Files.createFile(writeProbe);
            throw new IllegalStateException("Application directory was writable");
        } catch (FileSystemException denied) {
            if (denied instanceof NoSuchFileException) throw denied;
        }
        try (var arena = Arena.ofConfined()) {
            var linker = Linker.nativeLinker();
            var symbols = windows ? SymbolLookup.libraryLookup("ws2_32.dll", arena) : linker.defaultLookup();
            if (windows) {
                var startup = linker.downcallHandle(symbols.find("WSAStartup").orElseThrow(),
                        FunctionDescriptor.of(JAVA_INT, JAVA_SHORT, ADDRESS));
                int status = (int)startup.invokeExact((short)0x202, arena.allocate(512, 8));
                if (status != 0) throw new IllegalStateException("WSAStartup failed");
            }
            String error = windows ? "WSAGetLastError" : "errno";
            var layout = Linker.Option.captureStateLayout();
            var state = arena.allocate(layout);
            var socket = linker.downcallHandle(symbols.find("socket").orElseThrow(),
                    FunctionDescriptor.of(windows ? JAVA_LONG : JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT),
                    Linker.Option.captureCallState(error));
            long handle = ((Number)socket.invokeWithArguments(state, 2, 1, 6)).longValue();
            int status = state.get(JAVA_INT, layout.byteOffset(MemoryLayout.PathElement.groupElement(error)));
            if (handle != -1 || status != (windows ? 10013 : 1))
                throw new IllegalStateException("Expected socket permission denial");
            if (windows) linker.downcallHandle(symbols.find("WSACleanup").orElseThrow(),
                    FunctionDescriptor.of(JAVA_INT)).invokeWithArguments();
            System.err.println("Outside read, app write and IPv4 TCP socket denied");
        }
    }
}
