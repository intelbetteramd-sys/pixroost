package app.pixroost.desktop.shell;

import app.pixroost.desktop.MainKt;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.Frame;
import java.awt.SystemTray;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.jetbrains.skia.EncodedImageFormat;
import org.jetbrains.skia.Image;
import org.jetbrains.skiko.SkiaLayer;

/** Run under Xvfb without a desktop shell. Never inspect a user's desktop or use an existing profile. */
public final class NoTrayProbe {
    public static void main(String[] args) throws Exception {
        var root = Path.of(System.getenv("XDG_DATA_HOME"));
        if (!root.isAbsolute() || !root.getFileName().toString().startsWith("pixroost-no-tray-")
                || Files.exists(root.resolve("pixroost")) || SystemTray.isSupported()) {
            throw new IllegalStateException("Expected a fresh Xvfb session and profile");
        }
        var result = new CompletableFuture<Void>();
        Thread.ofPlatform().daemon().start(() -> {
            try {
                // Wait for the first layout and font load before recording the library.
                while (Frame.getFrames().length == 0) Thread.sleep(100);
                Thread.sleep(2500);
                for (int attempt = 0; attempt < 120 && !result.isDone(); attempt++) {
                    Thread.sleep(250);
                    EventQueue.invokeAndWait(() -> capture(result));
                }
                if (!result.isDone()) throw new AssertionError("No visible library window");
            } catch (Throwable failure) {
                failure.printStackTrace();
                System.exit(1);
            }
        });
        MainKt.main(new String[0]);
        result.get(5, TimeUnit.SECONDS);
        if (!Files.isRegularFile(root.resolve("pixroost/pixroost.db"))) throw new AssertionError("Missing library");
    }

    private static void capture(CompletableFuture<Void> result) {
        for (var window : Frame.getFrames()) {
            if (!window.isShowing() || !"Pixroost".equals(window.getTitle())) continue;
            var layer = layer(window);
            if (layer == null) continue;
            try (var bitmap = layer.screenshot()) {
                if (bitmap == null) continue;
                try (var image = Image.Companion.makeFromBitmap(bitmap);
                     var png = image.encodeToData(EncodedImageFormat.PNG, 100, 6)) {
                    Files.write(Path.of("desktop-no-tray.png"), png.getBytes());
                }
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
            result.complete(null);
            window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
            return;
        }
    }

    private static SkiaLayer layer(Component c) {
        if (c instanceof SkiaLayer found) return found;
        if (c instanceof Container parent) {
            for (var child : parent.getComponents()) {
                var found = layer(child);
                if (found != null) return found;
            }
        }
        return null;
    }
}
