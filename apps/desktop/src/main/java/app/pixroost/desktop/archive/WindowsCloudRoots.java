package app.pixroost.desktop.archive;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_CHAR;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.nio.charset.StandardCharsets.UTF_16LE;

/** Optional Windows probes. Missing DLLs and inaccessible settings leave the other hints available. */
final class WindowsCloudRoots {
    private static final int CF_SYNC_ROOT_INFO_PROVIDER = 2;
    private static final int PROVIDER_CHARS = 256;
    private static final int KEY_CHARS = 256;
    private static final int PATH_CHARS = 32768;
    private static final int DRIVE_REMOVABLE = 2;
    private static final int DRIVE_FIXED = 3;
    private static final int DRIVE_RAMDISK = 6;
    private static final int KEY_QUERY_VALUE = 0x0001;
    private static final int KEY_ENUMERATE_SUB_KEYS = 0x0008;
    private static final int RRF_RT_REG_SZ = 0x0002;
    private static final long HKCU = 0xffffffff80000001L;
    private static final String ACCOUNTS = "Software\\Microsoft\\OneDrive\\Accounts";

    private WindowsCloudRoots() {}

    static boolean localDrive(Path root) {
        try (var arena = Arena.ofConfined()) {
            var kernel = SymbolLookup.libraryLookup("kernel32.dll", arena);
            var type = function(kernel, "GetDriveTypeW", ADDRESS);
            int drive = (int) type.invokeExact(arena.allocateFrom(root.toString(), UTF_16LE));
            return drive == DRIVE_FIXED || drive == DRIVE_REMOVABLE || drive == DRIVE_RAMDISK;
        } catch (Error error) {
            throw error;
        } catch (Throwable unavailable) {
            return false;
        }
    }

    static String provider(Path path) {
        try (var arena = Arena.ofConfined()) {
            var cloud = systemLibrary(arena, "cldapi.dll");
            var query = function(cloud, "CfGetSyncRootInfoByPath", ADDRESS, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS);
            // CF_SYNC_ROOT_PROVIDER_INFO: DWORD status followed by WCHAR name[256] and version[256].
            var info = arena.allocate(Integer.BYTES + 2L * PROVIDER_CHARS * Character.BYTES, Integer.BYTES);
            var file = arena.allocateFrom(path.toString(), UTF_16LE);
            int result = (int) query.invokeExact(file, CF_SYNC_ROOT_INFO_PROVIDER, info, (int) info.byteSize(), NULL);
            return result == 0 ? info.getString(Integer.BYTES, UTF_16LE) : null;
        } catch (Error error) {
            throw error;
        } catch (Throwable unavailable) {
            return null;
        }
    }

    static List<String> oneDriveAccounts() {
        var roots = new ArrayList<String>();
        try (var arena = Arena.ofConfined()) {
            var registry = systemLibrary(arena, "advapi32.dll");
            var open = function(registry, "RegOpenKeyExW", ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
            var close = function(registry, "RegCloseKey", ADDRESS);
            var handle = arena.allocate(ADDRESS);
            int result = (int) open.invokeExact(MemorySegment.ofAddress(HKCU), arena.allocateFrom(ACCOUNTS, UTF_16LE),
                    0, KEY_ENUMERATE_SUB_KEYS | KEY_QUERY_VALUE, handle);
            if (result == 0) {
                var key = handle.get(ADDRESS, 0);
                try {
                    readAccounts(arena, registry, key, roots);
                } finally {
                    int ignored = (int) close.invokeExact(key);
                }
            }
        } catch (Error error) {
            throw error;
        } catch (Throwable unavailable) {
            // Keep any accounts already read.
        }
        return roots;
    }

    private static void readAccounts(Arena arena, SymbolLookup registry, MemorySegment key, List<String> roots)
            throws Throwable {
        var next = function(registry, "RegEnumKeyExW", ADDRESS, JAVA_INT, ADDRESS, ADDRESS,
                ADDRESS, ADDRESS, ADDRESS, ADDRESS);
        var get = function(registry, "RegGetValueW", ADDRESS, ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS);
        var name = arena.allocate(JAVA_CHAR, KEY_CHARS);
        var value = arena.allocateFrom("UserFolder", UTF_16LE);
        var path = arena.allocate(JAVA_CHAR, PATH_CHARS);
        var size = arena.allocate(JAVA_INT);
        for (int index = 0; ; index++) {
            size.set(JAVA_INT, 0, KEY_CHARS);
            int status = (int) next.invokeExact(key, index, name, size, NULL, NULL, NULL, NULL);
            if (status != 0) break;
            size.set(JAVA_INT, 0, (int) path.byteSize());
            int result = (int) get.invokeExact(key, name, value, RRF_RT_REG_SZ, NULL, path, size);
            if (result == 0) roots.add(path.getString(0, UTF_16LE));
        }
    }

    private static SymbolLookup systemLibrary(Arena arena, String dll) throws Throwable {
        var kernel = SymbolLookup.libraryLookup("kernel32.dll", arena);
        var directory = function(kernel, "GetSystemDirectoryW", ADDRESS, JAVA_INT);
        var buffer = arena.allocate(JAVA_CHAR, PATH_CHARS);
        int length = (int) directory.invokeExact(buffer, PATH_CHARS);
        if (length <= 0 || length >= PATH_CHARS) throw new IllegalStateException("Cannot locate System32");
        return SymbolLookup.libraryLookup(Path.of(buffer.getString(0, UTF_16LE), dll), arena);
    }

    private static MethodHandle function(SymbolLookup library, String name, MemoryLayout... arguments) {
        return Linker.nativeLinker().downcallHandle(library.find(name).orElseThrow(),
                FunctionDescriptor.of(JAVA_INT, arguments));
    }
}
