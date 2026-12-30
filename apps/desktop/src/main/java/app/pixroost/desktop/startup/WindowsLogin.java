package app.pixroost.desktop.startup;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_CHAR;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.nio.charset.StandardCharsets.UTF_16LE;

final class WindowsLogin {
    private static final MemorySegment HKCU = MemorySegment.ofAddress(0xffffffff80000001L);
    private static final String RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    private static final String NAME = "Pixroost";
    private static final int REG_SZ = 1;
    private static final int RRF_RT_REG_SZ = 0x0002;
    private static final int RRF_NOEXPAND = 0x10000000;
    private static final int ERROR_FILE_NOT_FOUND = 2;
    private static final int ERROR_INSUFFICIENT_BUFFER = 122;
    private static final int APPMODEL_ERROR_NO_PACKAGE = 15700;
    private static final int BUFFER_CHARS = 32768;

    private WindowsLogin() {}

    /** Use the machine installation root, independent of the caller’s environment. */
    static Path programFiles() throws IOException {
        var machine = MemorySegment.ofAddress(0xffffffff80000002L);
        String configured = readString(machine, "Software\\Microsoft\\Windows\\CurrentVersion", "ProgramFilesDir");
        if (configured == null || !Path.of(configured).isAbsolute()) throw new IOException("Missing Program Files");
        return Path.of(configured).toRealPath();
    }

    static boolean packaged() {
        try (var arena = Arena.ofConfined()) {
            var kernel = SymbolLookup.libraryLookup("kernel32.dll", arena);
            var probe = function(kernel, "GetCurrentPackageFullName", ADDRESS, ADDRESS);
            int status = (int) probe.invokeExact(arena.allocate(JAVA_INT), NULL);
            return switch (status) {
                case APPMODEL_ERROR_NO_PACKAGE -> false;
                case ERROR_INSUFFICIENT_BUFFER, 0 -> true;
                default -> throw new IOException("GetCurrentPackageFullName: " + status);
            };
        } catch (Error error) {
            throw error;
        } catch (Throwable failure) {
            throw new IllegalStateException("Cannot determine Windows package identity", failure);
        }
    }

    static String read() throws IOException {
        return readString(HKCU, RUN, NAME);
    }

    private static String readString(MemorySegment root, String path, String name) throws IOException {
        try (var arena = Arena.ofConfined()) {
            var get = function(registry(arena), "RegGetValueW", ADDRESS, ADDRESS, ADDRESS, JAVA_INT,
                    ADDRESS, ADDRESS, ADDRESS);
            var data = arena.allocate(JAVA_CHAR, BUFFER_CHARS);
            var size = arena.allocateFrom(JAVA_INT, (int) data.byteSize());
            int status = (int) get.invokeExact(root, arena.allocateFrom(path, UTF_16LE),
                    arena.allocateFrom(name, UTF_16LE), RRF_RT_REG_SZ | RRF_NOEXPAND, NULL, data, size);
            if (status == ERROR_FILE_NOT_FOUND) return null;
            if (status != 0) throw new IOException("RegGetValueW: " + status);
            int bytes = size.get(JAVA_INT, 0);
            if (bytes < Character.BYTES || bytes % Character.BYTES != 0) throw new IOException("Invalid REG_SZ size");
            var value = UTF_16LE.newDecoder().decode(data.asSlice(0, bytes).asByteBuffer()).toString();
            if (value.indexOf('\0') != value.length() - 1) throw new IOException("Invalid REG_SZ terminator");
            return value.substring(0, value.length() - 1);
        } catch (Error | IOException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IOException("Cannot read Windows login command", failure);
        }
    }

    static void write(String command) throws IOException {
        try (var arena = Arena.ofConfined()) {
            var registry = registry(arena);
            var path = arena.allocateFrom(RUN, UTF_16LE);
            var name = arena.allocateFrom(NAME, UTF_16LE);
            if (command == null) {
                var delete = function(registry, "RegDeleteKeyValueW", ADDRESS, ADDRESS, ADDRESS);
                int status = (int) delete.invokeExact(HKCU, path, name);
                if (status != 0 && status != ERROR_FILE_NOT_FOUND) {
                    throw new IOException("RegDeleteKeyValueW: " + status);
                }
            } else {
                if (command.length() >= BUFFER_CHARS || command.indexOf('\0') >= 0
                        || !UTF_16LE.newEncoder().canEncode(command)) {
                    throw new IOException("Invalid Windows login command");
                }
                var set = function(registry, "RegSetKeyValueW", ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT);
                var data = arena.allocateFrom(command, UTF_16LE);
                int status = (int) set.invokeExact(HKCU, path, name, REG_SZ, data, Math.toIntExact(data.byteSize()));
                if (status != 0) throw new IOException("RegSetKeyValueW: " + status);
            }
        } catch (Error | IOException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IOException("Cannot change Windows login command", failure);
        }
    }

    private static SymbolLookup registry(Arena arena) throws Throwable {
        var kernel = SymbolLookup.libraryLookup("kernel32.dll", arena);
        var directory = function(kernel, "GetSystemDirectoryW", ADDRESS, JAVA_INT);
        var buffer = arena.allocate(JAVA_CHAR, BUFFER_CHARS);
        int length = (int) directory.invokeExact(buffer, BUFFER_CHARS);
        if (length <= 0 || length >= BUFFER_CHARS) throw new IOException("Cannot locate System32");
        return SymbolLookup.libraryLookup(Path.of(buffer.getString(0, UTF_16LE), "advapi32.dll"), arena);
    }

    private static MethodHandle function(SymbolLookup library, String name, MemoryLayout... arguments) {
        return Linker.nativeLinker().downcallHandle(library.find(name).orElseThrow(),
                FunctionDescriptor.of(JAVA_INT, arguments));
    }
}
