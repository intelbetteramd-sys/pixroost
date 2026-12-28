package app.pixroost.desktop.video.win;

import app.pixroost.desktop.video.DecoderProcess;
import app.pixroost.desktop.video.LaunchPlan;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static app.pixroost.desktop.video.win.Win32Constants.*;
import static java.lang.foreign.MemorySegment.NULL;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.nio.charset.StandardCharsets.UTF_16LE;

/** Windows x64 only. The caller verifies the installation, worker classpath and JVM arguments. */
public final class WindowsDecoder {
    private WindowsDecoder() {}

    public static DecoderProcess launch(LaunchPlan plan) throws IOException {
        if (!System.getProperty("os.name").startsWith("Windows")
                || !"amd64".equalsIgnoreCase(System.getProperty("os.arch")) || ADDRESS.byteSize() != POINTER) {
            throw new IOException("Windows x64 required");
        }
        try {
            return start(plan.java, plan.jar, plan.libraries, plan.options);
        } catch (LinkageError | RuntimeException failure) {
            throw new IOException("Windows decoder isolation unavailable", failure);
        }
    }

    private static DecoderProcess start(Path java, Path jar, Path vlc, List<String> args) throws IOException {
        var decoder = new Running();
        try (var arena = Arena.ofConfined()) {
            var command = DecoderCommand.prepare(arena, java, jar, vlc, args);
            var state = Win32.state(arena);
            decoder.configureJob(arena, state);
            var sid = decoder.createProfile(arena, state);
            try {
                decoder.createSuspended(arena, state, command, sid);
            } finally {
                Win32.FREE_SID.invoke(sid);
            }
            try {
                int previous = (int) Win32.RESUME.call(state, decoder.thread);
                if (previous == -1) throw Win32.RESUME.failure(state);
                if (previous != 1) throw new IOException("Unexpected decoder suspension count");
            } finally {
                decoder.releaseThread();
            }
            return decoder;
        } catch (Throwable failure) {
            decoder.close();
            throw failure;
        }
    }

    private static final class Running implements DecoderProcess {
        private final DecoderPipe stdin = new DecoderPipe();
        private final DecoderPipe stdout = new DecoderPipe();
        private final DecoderPipe stderr = new DecoderPipe();
        private final OutputStream input = stdin.sink();
        private final InputStream output = stdout.source();
        private final InputStream frames = stderr.source();
        private MemorySegment job = NULL;
        private MemorySegment process = NULL;
        private MemorySegment thread = NULL;
        private String profile;
        private long pid;
        private boolean closed;

        private MemorySegment createProfile(Arena arena, MemorySegment state) throws IOException {
            String unique = "Pixroost.Decoder." + UUID.randomUUID().toString().replace("-", "");
            var name = arena.allocateFrom(unique, UTF_16LE);
            var out = arena.allocate(ADDRESS);
            int hr = (int) Win32.CREATE_PROFILE.call(state, name, name, name, NULL, 0, out);
            if (hr != 0) throw new IOException("CreateAppContainerProfile HRESULT " + Integer.toHexString(hr));
            profile = unique;
            var sid = out.get(ADDRESS, 0);
            if (sid.equals(NULL)) throw new IOException("Missing AppContainer SID");
            return sid;
        }

        private void deleteProfile() {
            if (profile == null) return;
            try (var arena = Arena.ofConfined()) {
                int hr = (int) Win32.DELETE_PROFILE.invoke(arena.allocateFrom(profile, UTF_16LE));
                if (hr != 0) {
                    System.getLogger(WindowsDecoder.class.getName()).log(System.Logger.Level.WARNING,
                            "DeleteAppContainerProfile HRESULT " + Integer.toHexString(hr));
                }
            }
        }

        private void configureJob(Arena arena, MemorySegment state) throws IOException {
            job = (MemorySegment) Win32.CREATE_JOB.call(state, NULL, NULL);
            if (job.equals(NULL)) throw Win32.CREATE_JOB.failure(state);
            var limits = arena.allocate(EXTENDED_LIMIT_SIZE, POINTER);
            limits.set(JAVA_INT, LIMIT_FLAGS, JOB_OBJECT_LIMIT_ACTIVE_PROCESS | JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE);
            limits.set(JAVA_INT, ACTIVE_PROCESS_LIMIT, 1);
            Win32.SET_LIMITS.check(state, job, JOB_OBJECT_EXTENDED_LIMIT_INFORMATION, limits, EXTENDED_LIMIT_SIZE);
        }

        private void createSuspended(Arena arena, MemorySegment state, DecoderCommand command, MemorySegment sid)
                throws IOException {
            var start = arena.allocate(STARTUP_INFO_EX_SIZE, POINTER);
            start.set(JAVA_INT, 0, STARTUP_INFO_EX_SIZE);
            start.set(JAVA_INT, STARTUP_FLAGS, STARTF_USESTDHANDLES);
            var info = arena.allocate(PROCESS_INFORMATION_SIZE, POINTER);
            int flags = CREATE_NO_WINDOW | EXTENDED_STARTUPINFO_PRESENT | CREATE_UNICODE_ENVIRONMENT | CREATE_SUSPENDED;

            // Limit the inheritable window to one decoder launch. The handle list excludes the job and parent ends.
            synchronized (Running.class) {
                try (var attributes = new DecoderAttributes(arena, state)) {
                    var handles = start.asSlice(STARTUP_STDIN, STARTUP_ATTRIBUTES - STARTUP_STDIN);
                    handles.setAtIndex(ADDRESS, 0, stdin.open(arena, true));
                    handles.setAtIndex(ADDRESS, 1, stdout.open(arena, false));
                    handles.setAtIndex(ADDRESS, 2, stderr.open(arena, false));
                    start.set(ADDRESS, STARTUP_ATTRIBUTES, attributes.prepare(job, handles, sid));
                    Win32.CREATE.check(state, command.executable(), command.line(), NULL, NULL, 1, flags,
                            command.environment(), command.cwd(), start, info);
                    process = info.get(ADDRESS, 0);
                    thread = info.get(ADDRESS, POINTER);
                    pid = Integer.toUnsignedLong(info.get(JAVA_INT, POINTER * 2));
                } finally {
                    stdin.releaseChild();
                    stdout.releaseChild();
                    stderr.releaseChild();
                }
            }
        }

        private void releaseThread() {
            Win32.close(thread);
            thread = NULL;
        }

        @Override public long processId() { return pid; }
        @Override public InputStream output() { return output; }
        @Override public InputStream frames() { return frames; }
        @Override public OutputStream input() { return input; }

        @Override
        public synchronized boolean isAlive() {
            return !closed && (int) Win32.WAIT.invoke(process, 0) == WAIT_TIMEOUT;
        }

        @Override
        public synchronized void close() {
            if (closed) return;
            closed = true;
            // Do not acquire a pipe monitor until killing the only possible peer of each blocking operation.
            try {
                Win32.close(job);
                releaseThread();
                if (!process.equals(NULL)) {
                    Win32.WAIT.invoke(process, EXIT_TIMEOUT_MS);
                    Win32.close(process);
                }
                stdin.close();
                stdout.close();
                stderr.close();
            } finally {
                deleteProfile();
            }
        }
    }
}
