package app.pixroost.desktop.video;

import app.pixroost.desktop.video.mp4.Mp4Profile;
import app.pixroost.desktop.video.win.WindowsDecoder;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** A specific installation, never a path taken from a clip, environment variable or registry. */
final class DecoderInstallation implements DecoderFactory {
    private final Path runtime, worker, libraries;
    private final String expected;
    private final boolean windows;
    private final boolean installed;
    private static final String WORKER = "app.pixroost.desktop.video.worker.VideoWorker";

    DecoderInstallation(Path runtime, Path worker, Path libraries, String expected) {
        this(runtime, worker, libraries, expected, false);
    }

    DecoderInstallation(Path runtime, Path worker, Path libraries, String expected, boolean installed) {
        this.installed = installed;
        this.runtime = runtime;
        this.worker = worker;
        this.libraries = libraries;
        this.expected = expected;
        windows = System.getProperty("os.name").startsWith("Windows");
    }

    /** Release builds have no embedded trial manifest. */
    static Optional<DecoderInstallation> forDistribution() {
        return InstalledVideo.locate();
    }

    @Override public DecoderProcess open(Mp4Profile profile, long size, long offsetMs) throws IOException {
        var plan = verify(profile, size, offsetMs);
        if (windows) return WindowsDecoder.launch(plan);
        return LinuxDecoder.launch(runtime, worker, libraries, plan.options);
    }

    void verifyFiles() throws IOException {
        if (installed) InstalledVideo.checkPermissions();
        if (!Set.of("amd64", "x86_64").contains(System.getProperty("os.arch")) ||
                (!windows && !System.getProperty("os.name").equals("Linux"))) throw new IOException();
        Path java = runtime.resolve(windows ? "bin/java.exe" : "bin/java");
        for (Path path : List.of(java, worker, libraries)) {
            if (!path.isAbsolute() || !path.equals(path.toRealPath()) ||
                    path.toString().indexOf(File.pathSeparatorChar) >= 0) throw new IOException("Untrusted path");
        }
        if (!Files.isRegularFile(worker) || !Files.isRegularFile(java) ||
                !RuntimeInventory.matches(libraries, worker, runtime, expected)) throw new IOException("Unverified installation");
    }

    LaunchPlan verify(Mp4Profile profile, long size, long offsetMs) throws IOException {
        verifyFiles();
        Path java = runtime.resolve(windows ? "bin/java.exe" : "bin/java");
        var options = List.of("-XX:-UsePerfData", "-XX:ActiveProcessorCount=2", "-Xmx128m",
                "--enable-native-access=ALL-UNNAMED", "-cp", windows ? worker.toString() : "/worker.jar", WORKER,
                windows ? libraries.resolve("libvlc.dll").toString() : "/usr/lib/x86_64-linux-gnu/libvlc.so.5",
                Long.toString(size), Integer.toString(profile.width()), Integer.toString(profile.height()),
                Long.toString(offsetMs));
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        return new LaunchPlan(java, worker, libraries, options);
    }
}
