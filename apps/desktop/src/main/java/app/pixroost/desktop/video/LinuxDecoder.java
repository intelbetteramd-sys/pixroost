package app.pixroost.desktop.video;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Only the explicit runtime closure is visible. No host /home, /run, system bus, display or audio sockets. */
final class LinuxDecoder implements DecoderProcess {
    private final Process process;

    LinuxDecoder(Process process) { this.process = process; }

    static DecoderProcess launch(Path runtime, Path worker, Path libraries, List<String> options) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command(runtime, worker, libraries, options));
        builder.environment().clear();
        return new LinuxDecoder(builder.start());
    }

    static List<String> command(Path runtime, Path worker, Path libraries, List<String> options) throws IOException {
        Path bwrap = Path.of("/usr/bin/bwrap");
        if (!Files.isExecutable(bwrap) || !Files.isRegularFile(bwrap, LinkOption.NOFOLLOW_LINKS)
                || (int)Files.getAttribute(bwrap, "unix:uid") != 0 ||
                ((int)Files.getAttribute(bwrap, "unix:mode") & 0022) != 0)
            throw new IOException("No trusted sandbox");
        String libs = "/usr/lib/x86_64-linux-gnu";
        var args = new ArrayList<>(List.of(bwrap.toString(), "--unshare-all", "--die-with-parent",
                "--new-session", "--cap-drop", "ALL", "--clearenv", "--setenv", "LANG", "C.UTF-8",
                "--setenv", "HOME", "/tmp", "--proc", "/proc", "--dev", "/dev", "--tmpfs", "/tmp",
                "--ro-bind", libraries.toString(), libs, "--symlink", "usr/lib", "/lib",
                "--symlink", libs + "/ld-linux-x86-64.so.2", "/lib64/ld-linux-x86-64.so.2",
                "--ro-bind", runtime.toString(), "/runtime", "--ro-bind", worker.toString(), "/worker.jar",
                "--chdir", "/", "--", "/runtime/bin/java"));
        args.addAll(options);
        return List.copyOf(args);
    }

    public InputStream output() { return process.getInputStream(); }
    public InputStream frames() { return process.getErrorStream(); }
    public OutputStream input() { return process.getOutputStream(); }
    public boolean isAlive() { return process.isAlive(); }
    public void close() {
        process.destroyForcibly();
        try {
            if (!process.waitFor(3, TimeUnit.SECONDS)) throw new IllegalStateException("Decoder did not exit");
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
