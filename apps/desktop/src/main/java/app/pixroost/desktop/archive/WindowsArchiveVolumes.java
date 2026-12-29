package app.pixroost.desktop.archive;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.*;
import static java.nio.charset.StandardCharsets.UTF_16LE;

/** Read-only hints for defaults. A fixed USB disk is not necessarily an internal drive. */
public final class WindowsArchiveVolumes {
    private WindowsArchiveVolumes() {}

    private static final int DRIVE_FIXED = 3;
    private static final int SHARE_READ_WRITE = 3;
    private static final int OPEN_EXISTING = 3;
    private static final int IOCTL_STORAGE_QUERY_PROPERTY = 0x2d1400;
    private static final int REMOVABLE_OFFSET = 10;
    private static final int BUS_OFFSET = 28;
    private static final int CSIDL_MYPICTURES = 0x27;
    private static final SymbolLookup KERNEL = SymbolLookup.libraryLookup("kernel32.dll", Arena.global());
    private static final MethodHandle TYPE = bind("GetDriveTypeW", JAVA_INT, ADDRESS);
    private static final MethodHandle OPEN = bind("CreateFileW", ADDRESS, ADDRESS, JAVA_INT, JAVA_INT,
            ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
    private static final MethodHandle QUERY = bind("DeviceIoControl", JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT,
            ADDRESS, JAVA_INT, ADDRESS, ADDRESS);
    private static final MethodHandle CLOSE = bind("CloseHandle", JAVA_INT, ADDRESS);

    private static MethodHandle bind(String name, java.lang.foreign.MemoryLayout result,
                                     java.lang.foreign.MemoryLayout... args) {
        return Linker.nativeLinker().downcallHandle(KERNEL.findOrThrow(name), FunctionDescriptor.of(result, args));
    }

    public static boolean internal(Path root) {
        try (var arena = Arena.ofConfined()) {
            String drive = root.toString();
            if (!drive.matches("[A-Za-z]:\\\\") ||
                    (int) TYPE.invokeExact(arena.allocateFrom(drive, UTF_16LE)) != DRIVE_FIXED) return false;
            var name = arena.allocateFrom("\\\\.\\" + drive.substring(0, 2), UTF_16LE);
            var handle = (MemorySegment) OPEN.invokeExact(name, 0, SHARE_READ_WRITE, NULL, OPEN_EXISTING, 0, NULL);
            if (handle.address() == -1) return false;
            try {
                // StorageDeviceProperty, PropertyStandardQuery. Only the fixed header is needed.
                var query = arena.allocate(12, 4);
                var result = arena.allocate(4096, 4);
                var length = arena.allocate(JAVA_INT);
                int ok = (int) QUERY.invokeExact(handle, IOCTL_STORAGE_QUERY_PROPERTY, query, 12, result, 4096,
                        length, NULL);
                if (ok == 0 || length.get(JAVA_INT, 0) < BUS_OFFSET + 4 || result.get(JAVA_BYTE, REMOVABLE_OFFSET) != 0)
                    return false;
                return switch (result.get(JAVA_INT, BUS_OFFSET)) {
                    case 1, 3, 8, 10, 11, 16, 17, 18, 19 -> true; // SCSI, ATA, RAID, SAS, SATA, Spaces, NVMe, SCM, UFS
                    default -> false;
                };
            } finally {
                CLOSE.invoke(handle);
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        } catch (Throwable failure) {
            throw new AssertionError(failure);
        }
    }

    public static Path pictures(Path fallback) {
        try (var arena = Arena.ofConfined()) {
            var shell = SymbolLookup.libraryLookup("shell32.dll", arena);
            var get = Linker.nativeLinker().downcallHandle(shell.findOrThrow("SHGetFolderPathW"),
                    FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS));
            var buffer = arena.allocate(JAVA_CHAR, 260);
            if ((int) get.invokeExact(NULL, CSIDL_MYPICTURES, NULL, 0, buffer) == 0) {
                var path = Path.of(buffer.getString(0, UTF_16LE));
                if (path.isAbsolute()) return path;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return fallback;
        } catch (Throwable failure) {
            throw new AssertionError(failure);
        }
        return fallback;
    }
}
