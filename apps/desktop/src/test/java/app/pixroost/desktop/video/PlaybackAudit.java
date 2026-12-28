package app.pixroost.desktop.video;

import app.pixroost.desktop.video.mp4.Mp4Profile;
import app.pixroost.desktop.video.win.WindowsDecoder;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Only inside the disposable package check. Never copy raw trace records to test reports. */
final class PlaybackAudit implements DecoderFactory, AutoCloseable {
    private final DecoderInstallation installation;
    private final boolean windows = System.getProperty("os.name").startsWith("Windows");
    private final Path directory;

    PlaybackAudit(DecoderInstallation installation) throws Exception {
        if (!"github-hosted".equals(System.getenv("PIXROOST_RUNNER")) ||
                !"true".equals(System.getenv("GITHUB_ACTIONS"))) throw new IOException("Hosted VM required");
        this.installation = installation;
        directory = Files.createTempDirectory(Path.of(System.getenv("RUNNER_TEMP")), "decoder-audit-");
        if (windows) {
            Files.writeString(Path.of(System.getenv("GITHUB_ENV")), "PIXROOST_TRACE_DIRECTORY=" + directory +
                    System.lineSeparator(), StandardOpenOption.APPEND);
            etw("Start");
        }
    }

    public DecoderProcess open(Mp4Profile profile, long size, long offset) throws IOException {
        LaunchPlan plan = installation.verify(profile, size, offset);
        if (windows) {
            var decoder = WindowsDecoder.launch(plan);
            try {
                Files.writeString(directory.resolve("worker.pid"), Long.toString(decoder.processId()), StandardOpenOption.CREATE_NEW);
                return decoder;
            } catch (Throwable problem) {
                decoder.close();
                throw problem;
            }
        }
        return linux(directory.resolve("worker.trace"), plan.java.getParent().getParent(), plan.jar, plan.libraries, plan.options);
    }

    static LinuxDecoder linux(Path trace, Path runtime, Path jar, Path libraries, List<String> options) throws IOException {
        var args = new ArrayList<>(List.of("/usr/bin/strace", "-f", "-qq", "-e",
                "trace=execve,open,openat,openat2,socket,connect,bind,listen", "-o", trace.toString()));
        args.addAll(LinuxDecoder.command(runtime, jar, libraries, options));
        var builder = new ProcessBuilder(args);
        builder.environment().clear();
        return new LinuxDecoder(builder.start());
    }

    private void etw(String action) throws Exception {
        var shell = Path.of(System.getenv("SystemRoot"), "System32/WindowsPowerShell/v1.0/powershell.exe");
        var script = Path.of(System.getenv("GITHUB_WORKSPACE"), "tools/video/windows-audit.ps1");
        var command = new ProcessBuilder(shell.toString(), "-NoProfile", "-NonInteractive", "-File", script.toString(),
                "-Action", action, "-Directory", directory.toString()).redirectError(ProcessBuilder.Redirect.DISCARD);
        var process = command.start();
        try {
            if (!process.waitFor(120, TimeUnit.SECONDS)) throw new IOException("Timed out reading worker events");
            var summary = new String(process.getInputStream().readNBytes(512), java.nio.charset.StandardCharsets.US_ASCII).trim();
            if (!summary.matches("windows-audit [a-zA-Z0-9= ]+")) throw new IOException("Invalid audit output");
            System.out.println("Worker audit " + summary);
            if (process.exitValue() != 0 || (action.equals("Stop") && !summary.matches(
                    "windows-audit status=observed vlc=[1-9][0-9]* media=0 srt=0 covers=0 tcp=0 udp=0")))
                throw new IOException("Unexpected or inconclusive decoder activity");
        } finally { if (process.isAlive()) process.destroyForcibly(); }
    }

    private void trace() throws IOException {
        int modules = 0, media = 0, network = 0;
        var external = Pattern.compile("(?i)[.](mp4|mov|m4v|srt|m3u8?|pls|jpe?g|png|gif|webp|aac|mp3|wav)[\"]");
        boolean inWorker = false;
        try (var file = Files.newBufferedReader(directory.resolve("worker.trace"))) {
            for (String line; (line = file.readLine()) != null;) {
                if (!inWorker) {
                    inWorker = line.contains("execve(\"/runtime/bin/java\"");
                    continue;
                }
                if (line.contains("libvlc.so") || line.contains("_plugin.so")) modules++;
                if (external.matcher(line).find()) media++;
                if (line.contains("AF_INET") || line.contains("listen(")) network++;
            }
        }
        System.out.printf("Worker audit Linux vlc=%d media=%d network=%d%n", modules, media, network);
        if (!inWorker || modules == 0 || media != 0 || network != 0) throw new IOException("Unexpected decoder activity");
    }

    public void close() throws Exception {
        try {
            if (windows) etw("Stop"); else trace();
        } finally {
            Files.deleteIfExists(directory.resolve("worker.trace"));
            Files.deleteIfExists(directory.resolve("worker.pid"));
            Files.deleteIfExists(directory);
        }
    }
}
