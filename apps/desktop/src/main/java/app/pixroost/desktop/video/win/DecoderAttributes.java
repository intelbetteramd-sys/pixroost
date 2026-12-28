package app.pixroost.desktop.video.win;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;

import static app.pixroost.desktop.video.win.Win32Constants.*;
import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.nio.charset.StandardCharsets.UTF_16LE;

/** All pointers in the attribute list must remain valid through CreateProcessW and list deletion. */
final class DecoderAttributes implements AutoCloseable {
    private final Arena arena;
    private final MemorySegment state;
    private final MemorySegment groups;
    private final MemorySegment groupCount;
    private final MemorySegment caps;
    private final MemorySegment capCount;
    private MemorySegment attributes = NULL;

    DecoderAttributes(Arena arena, MemorySegment state) {
        this.arena = arena;
        this.state = state;
        groups = arena.allocate(ADDRESS);
        groupCount = arena.allocate(JAVA_INT);
        caps = arena.allocate(ADDRESS);
        capCount = arena.allocate(JAVA_INT);
    }

    MemorySegment prepare(MemorySegment job, MemorySegment handles, MemorySegment sid) throws IOException {
        var security = capabilities(sid);
        var size = arena.allocate(JAVA_LONG);
        int result = (int) Win32.INIT.call(state, NULL, ATTRIBUTE_COUNT, 0, size);
        if (result != 0 || Win32.error(state) != ERROR_INSUFFICIENT_BUFFER || size.get(JAVA_LONG, 0) <= 0) {
            throw Win32.INIT.failure(state);
        }
        var buffer = arena.allocate(size.get(JAVA_LONG, 0), POINTER);
        Win32.INIT.check(state, buffer, ATTRIBUTE_COUNT, 0, size);
        attributes = buffer;
        add(SECURITY_CAPABILITIES, security);
        add(ALL_APPLICATION_PACKAGES_POLICY, arena.allocateFrom(JAVA_INT, ALL_APPLICATION_PACKAGES_OPT_OUT));
        add(HANDLE_LIST, handles);
        add(JOB_LIST, arena.allocateFrom(ADDRESS, job));
        return attributes;
    }

    private void add(long key, MemorySegment value) throws IOException {
        Win32.UPDATE.check(state, attributes, 0, key, value, value.byteSize(), NULL, NULL);
    }

    private MemorySegment capabilities(MemorySegment sid) throws IOException {
        Win32.DERIVE_CAPS.check(state, arena.allocateFrom("registryRead", UTF_16LE),
                groups, groupCount, caps, capCount);
        int count = capCount.get(JAVA_INT, 0);
        if (count <= 0 || caps.get(ADDRESS, 0).equals(NULL)) throw new IOException("Missing registryRead");
        var pointers = caps.get(ADDRESS, 0).reinterpret((long) count * POINTER);
        var entries = arena.allocate((long) count * SID_AND_ATTRIBUTES_SIZE, POINTER);
        for (int i = 0; i < count; ++i) {
            long offset = (long) i * SID_AND_ATTRIBUTES_SIZE;
            entries.set(ADDRESS, offset, pointers.getAtIndex(ADDRESS, i));
            entries.set(JAVA_INT, offset + POINTER, SE_GROUP_ENABLED);
        }
        var security = arena.allocate(SECURITY_CAPABILITIES_SIZE, POINTER);
        security.set(ADDRESS, 0, sid);
        security.set(ADDRESS, POINTER, entries);
        security.set(JAVA_INT, CAPABILITY_COUNT, count);
        return security;
    }

    @Override
    public void close() {
        if (!attributes.equals(NULL)) Win32.DELETE.invoke(attributes);
        freeArray(caps, capCount);
        freeArray(groups, groupCount);
    }

    private static void freeArray(MemorySegment slot, MemorySegment count) {
        var base = slot.get(ADDRESS, 0);
        if (base.equals(NULL)) return;
        int length = count.get(JAVA_INT, 0);
        var pointers = base.reinterpret((long) length * POINTER);
        for (int i = 0; i < length; ++i) Win32.LOCAL_FREE.invoke(pointers.getAtIndex(ADDRESS, i));
        Win32.LOCAL_FREE.invoke(base);
    }
}
