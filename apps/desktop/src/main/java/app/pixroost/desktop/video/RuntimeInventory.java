package app.pixroost.desktop.video;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.*;
import java.util.*;

/** Pin the worker, library dependencies, plugin directory contents, names and intra-tree symlinks together.
 * The containing installation must additionally be protected from writes by the package manager. */
final class RuntimeInventory {
    private static final int MAX_ENTRIES = 32_768;

    // Called by the private package builder using this image's own JRE, never by the GUI.
    public static void main(String[] args) throws IOException {
        if (args.length != 3) throw new IOException("Expected engine, worker, runtime");
        System.out.println(digest(Path.of(args[0]), Path.of(args[1]), Path.of(args[2])));
    }

    static boolean matches(Path root, Path worker, Path runtime, String expected) throws IOException {
        return expected != null && !expected.isBlank() && expected.equals(digest(root, worker, runtime));
    }

    static String digest(Path root, Path worker, Path runtime) throws IOException {
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException();
        MessageDigest hash;
        try { hash = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
        entry(hash, "worker", worker, null);
        tree(hash, runtime, "runtime/");
        tree(hash, root, "libraries/");
        return HexFormat.of().formatHex(hash.digest());
    }

    private static void tree(MessageDigest hash, Path root, String prefix) throws IOException {
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) throw new IOException();
        List<Path> paths;
        try (var tree = Files.walk(root)) {
            paths = tree.skip(1).limit(MAX_ENTRIES + 1L).sorted().toList();
        }
        if (paths.size() > MAX_ENTRIES) throw new IOException();
        for (Path item : paths) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            var name = root.relativize(item).toString().replace(File.separatorChar, '/');
            entry(hash, prefix + name, item, System.getProperty("os.name").startsWith("Windows") ? null : root);
        }
    }

    private static void entry(MessageDigest hash, String key, Path file, Path linkRoot) throws IOException {
        var attrs = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
        byte[] name = key.getBytes(StandardCharsets.UTF_8);
        hash.update(ByteBuffer.allocate(4).putInt(name.length).array());
        hash.update(name);
        if (attrs.isDirectory() && !attrs.isOther()) {
            hash.update((byte)'D');
        } else if (attrs.isRegularFile() && !attrs.isOther()) {
            hash.update((byte)'F');
            hash.update(ByteBuffer.allocate(8).putLong(attrs.size()).array());
            try (var in = new DigestInputStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS), hash)) {
                if (in.transferTo(OutputStream.nullOutputStream()) != attrs.size()) throw new IOException();
            }
        } else if (linkRoot != null && attrs.isSymbolicLink()) {
            var target = Files.readSymbolicLink(file);
            if (target.isAbsolute() || !file.getParent().resolve(target).normalize().startsWith(linkRoot))
                throw new IOException("External library link");
            hash.update((byte)'L');
            byte[] data = target.toString().getBytes(StandardCharsets.UTF_8);
            hash.update(ByteBuffer.allocate(4).putInt(data.length).array());
            hash.update(data);
        } else throw new IOException("Unsupported entry");
    }
    private RuntimeInventory() {}
}
