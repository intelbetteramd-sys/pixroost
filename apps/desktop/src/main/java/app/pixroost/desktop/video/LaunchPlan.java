package app.pixroost.desktop.video;

import java.nio.file.Path;
import java.util.List;

/** Only the trusted broker package can construct an invocation. No caller-supplied command line. */
public final class LaunchPlan {
    public final Path java, jar, libraries;
    public final List<String> options;

    LaunchPlan(Path java, Path jar, Path libraries, List<String> options) {
        this.java = java;
        this.jar = jar;
        this.libraries = libraries;
        this.options = List.copyOf(options);
    }
}
