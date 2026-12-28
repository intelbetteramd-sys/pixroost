package app.pixroost.desktop.video.win;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.List;

import static app.pixroost.desktop.video.win.Win32Constants.MAX_COMMAND_CHARS;
import static java.nio.charset.StandardCharsets.UTF_16LE;

record DecoderCommand(MemorySegment executable, MemorySegment line, MemorySegment environment, MemorySegment cwd) {
    static DecoderCommand prepare(Arena arena, Path java, Path jar, Path vlc, List<String> args) throws IOException {
        for (var path : List.of(java, jar, vlc)) {
            if (!path.isAbsolute() || path.toString().contains(";")) {
                throw new IOException("Invalid decoder path");
            }
        }
        var bin = java.getParent();
        var system = Win32.SYSTEM;
        var root = system.getParent();
        String path = String.join(";", vlc.toString(), bin.toString(), bin.resolve("server").toString(),
                system.toString());
        // Sorted UTF-16 block. allocateFrom adds the second terminating NUL.
        String environment = inherited("APPDATA") + "JAVA_HOME=" + bin.getParent() + "\0"
                + inherited("LOCALAPPDATA") + "PATH=" + path + "\0SYSTEMROOT=" + root + "\0"
                + inherited("TEMP") + inherited("TMP") + inherited("USERPROFILE") + "WINDIR=" + root + "\0";
        var line = new StringBuilder();
        quote(line, java.toString());
        for (String arg : args) {
            line.append(' ');
            quote(line, arg);
        }
        return new DecoderCommand(arena.allocateFrom(java.toString(), UTF_16LE),
                arena.allocateFrom(line.toString(), UTF_16LE), arena.allocateFrom(environment, UTF_16LE),
                arena.allocateFrom(system.toString(), UTF_16LE));
    }

    private static String inherited(String name) throws IOException {
        String value = System.getenv(name);
        if (value == null || value.isEmpty()) throw new IOException("Missing " + name);
        return name + "=" + value + "\0";
    }

    // Windows CRT quoting. Escape runs of backslashes only before a quote or the closing delimiter.
    private static void quote(StringBuilder line, String arg) throws IOException {
        if (arg.indexOf('\0') >= 0 || arg.length() >= MAX_COMMAND_CHARS) {
            throw new IOException("Invalid decoder argument");
        }
        line.append('"');
        int slashes = 0;
        for (int i = 0; i < arg.length(); ++i) {
            char c = arg.charAt(i);
            if (c == '\\') {
                ++slashes;
            } else {
                line.repeat('\\', slashes);
                if (c == '"') line.repeat('\\', slashes + 1);
                line.append(c);
                slashes = 0;
            }
        }
        line.repeat('\\', slashes).repeat('\\', slashes).append('"');
        if (line.length() >= MAX_COMMAND_CHARS) throw new IOException("Decoder command too long");
    }
}
