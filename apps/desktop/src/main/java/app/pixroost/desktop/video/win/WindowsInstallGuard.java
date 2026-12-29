package app.pixroost.desktop.video.win;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.nio.file.Path;

import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.*;
import static java.nio.charset.StandardCharsets.UTF_16LE;

/** Checks one entry. The caller must check each ancestor starting at the trusted installation root. */
public final class WindowsInstallGuard {
    private WindowsInstallGuard() {}

    private static final int READ_CONTROL_AND_ATTRIBUTES = 0x20080;
    private static final int SHARE_ALL = 7;
    private static final int OPEN_EXISTING = 3;
    private static final int BACKUP_SEMANTICS_AND_OPEN_REPARSE_POINT = 0x02200000;
    private static final int FILE_ATTRIBUTE_TAG_INFO = 9;
    private static final int FILE_SYSTEM_CHARS = 32;
    private static final int REPARSE_POINT = 0x400;
    private static final int SE_FILE_OBJECT = 1;
    private static final int OWNER_AND_DACL = 5;
    private static final int INHERIT_ONLY = 8;
    private static final int ALLOW = 0;
    private static final int DENY = 1;
    // GENERIC_ALL/WRITE, WRITE_OWNER/DAC, DELETE, write attributes/EA/data, delete child, append.
    private static final int MUTATION = 0x500D0156;

    private static final SymbolLookup KERNEL = SymbolLookup.libraryLookup("kernel32.dll", Arena.global());
    private static final SymbolLookup ADVAPI =
            SymbolLookup.libraryLookup(Win32.SYSTEM.resolve("advapi32.dll"), Arena.global());
    private static final Win32.Call OPEN = bind(KERNEL, "CreateFileW", ADDRESS,
            ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS);
    private static final Win32.Call INFO = bind(KERNEL, "GetFileInformationByHandleEx", JAVA_INT,
            ADDRESS, JAVA_INT, ADDRESS, JAVA_INT);
    private static final Win32.Call VOLUME = bind(KERNEL, "GetVolumeInformationByHandleW", JAVA_INT,
            ADDRESS, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, JAVA_INT);
    private static final Win32.Call SECURITY = bind(ADVAPI, "GetSecurityInfo", JAVA_INT,
            ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS);

    private static Win32.Call bind(SymbolLookup dll, String name, MemoryLayout result, MemoryLayout... args) {
        var handle = Linker.nativeLinker().downcallHandle(dll.findOrThrow(name), FunctionDescriptor.of(result, args),
                Linker.Option.captureCallState("GetLastError"));
        return new Win32.Call(name, handle.asSpreader(Object[].class, args.length));
    }

    public static boolean protectedEntry(Path path) throws IOException {
        try (var arena = Arena.ofConfined()) {
            var state = Win32.state(arena);
            var name = arena.allocateFrom(path.toAbsolutePath().toString(), UTF_16LE);
            var file = (MemorySegment) OPEN.call(state, name, READ_CONTROL_AND_ATTRIBUTES, SHARE_ALL, NULL,
                    OPEN_EXISTING, BACKUP_SEMANTICS_AND_OPEN_REPARSE_POINT, NULL);
            if (file.address() == -1) throw OPEN.failure(state);
            try {
                var info = arena.allocate(JAVA_INT, 2);
                INFO.check(state, file, FILE_ATTRIBUTE_TAG_INFO, info, (int) info.byteSize());
                if ((info.get(JAVA_INT, 0) & REPARSE_POINT) != 0) return false;

                var type = arena.allocate(JAVA_CHAR, FILE_SYSTEM_CHARS);
                VOLUME.check(state, file, NULL, 0, NULL, NULL, NULL, type, FILE_SYSTEM_CHARS);
                return "NTFS".equals(type.getString(0, UTF_16LE)) && protectedSecurity(arena, state, file);
            } finally {
                Win32.close(file);
            }
        }
    }

    private static boolean protectedSecurity(Arena arena, MemorySegment state, MemorySegment file) throws IOException {
        var owner = arena.allocate(ADDRESS);
        var dacl = arena.allocate(ADDRESS);
        var descriptor = arena.allocate(ADDRESS);
        int error = (int) SECURITY.call(state, file, SE_FILE_OBJECT, OWNER_AND_DACL,
                owner, NULL, dacl, NULL, descriptor);
        if (error != 0) throw new IOException("GetSecurityInfo failed (Win32 " + error + ")");
        try {
            var sid = owner.get(ADDRESS, 0);
            var acl = dacl.get(ADDRESS, 0);
            if (sid.equals(NULL) || acl.equals(NULL)) return false;
            int length = Short.toUnsignedInt(acl.reinterpret(8).get(JAVA_SHORT, 2));
            int parts = Byte.toUnsignedInt(sid.reinterpret(8).get(JAVA_BYTE, 1));
            return trusted(sid.reinterpret(8 + 4L * parts))
                    && protectedAcl(acl.reinterpret(length));
        } finally {
            Win32.LOCAL_FREE.invoke(descriptor.get(ADDRESS, 0));
        }
    }

    // ACL header followed by variable-size ACEs. Reject unfamiliar grants, even if a deny might mask them.
    static boolean protectedAcl(MemorySegment acl) {
        int count = Short.toUnsignedInt(acl.get(JAVA_SHORT, 4));
        int offset = 8;
        for (int i = 0; i < count; i++) {
            int type = acl.get(JAVA_BYTE, offset);
            int flags = acl.get(JAVA_BYTE, offset + 1);
            int size = Short.toUnsignedInt(acl.get(JAVA_SHORT, offset + 2));
            if ((flags & INHERIT_ONLY) == 0 && type != DENY) {
                if (type != ALLOW) return false;
                int mask = acl.get(JAVA_INT, offset + 4);
                if ((mask & MUTATION) != 0 && !trusted(acl.asSlice(offset + 8, size - 8))) return false;
            }
            offset += size;
        }
        return true;
    }

    private static final MemorySegment SYSTEM = ntSid(18);
    private static final MemorySegment ADMINISTRATORS = ntSid(32, 544);
    private static final MemorySegment TRUSTED_INSTALLER =
            ntSid(80, 956008885, 3418522649L, 1831038044, 1853292631, 2271478464L);

    private static boolean trusted(MemorySegment sid) {
        return sid.mismatch(SYSTEM) == -1 || sid.mismatch(ADMINISTRATORS) == -1
                || sid.mismatch(TRUSTED_INSTALLER) == -1;
    }

    private static MemorySegment ntSid(long... parts) {
        var sid = MemorySegment.ofArray(new int[2 + parts.length]);
        sid.set(JAVA_BYTE, 0, (byte) 1);
        sid.set(JAVA_BYTE, 1, (byte) parts.length);
        sid.set(JAVA_BYTE, 7, (byte) 5); // SECURITY_NT_AUTHORITY
        for (int i = 0; i < parts.length; i++) sid.setAtIndex(JAVA_INT, i + 2, (int) parts[i]);
        return sid;
    }
}
