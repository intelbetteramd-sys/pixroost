package app.pixroost.desktop.firstrun;

import androidx.compose.ui.window.Application_desktopKt;
import app.pixroost.database.DesktopProfileDriver;
import app.pixroost.desktop.instance.DesktopInstance;
import app.pixroost.desktop.library.DesktopLibraryRuntime;
import app.pixroost.desktop.library.DesktopLibraryWindowKt;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.Frame;
import java.awt.SystemTray;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import kotlin.Unit;
import org.jetbrains.skia.EncodedImageFormat;
import org.jetbrains.skia.Image;
import org.jetbrains.skiko.SkiaLayer;

/** CI-only journey using the distribution's real Compose window and a fresh Xvfb profile. */
public final class SetupProbe {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(System.getenv("XDG_DATA_HOME"));
        if (!System.getProperty("os.name").startsWith("Linux") || SystemTray.isSupported()
                || !root.isAbsolute() || !root.getFileName().toString().startsWith("pixroost-no-tray-")
                || !root.equals(Path.of(System.getProperty("user.home")))) {
            throw new IllegalStateException("Expected a disposable Linux profile");
        }
        var profile = Files.createDirectory(root.resolve("pixroost"));
        var photos = Files.createDirectory(root.resolve("Summer"));
        app.pixroost.app.di.StartPixroostKoinKt.startPixroostKoin(app.pixroost.app.navigation.AppPlatform.Desktop);
        try (var instance = DesktopInstance.Companion.tryAcquire("SetupProbe");
             var runtime = Objects.requireNonNull(DesktopLibraryRuntime.Companion.open(profile, p -> new DesktopProfileDriver()))) {
            var result = new CompletableFuture<Void>();
            Thread.ofPlatform().daemon().start(() -> {
                try {
                    var setup = runtime.getSetup();
                    var window = window();
                    record(setup, SetupStep.Welcome, window);
                    setup.next(setup.getState().getValue(), false);
                    await(setup, SetupStep.Archive);
                    var archive = Files.createDirectory(root.resolve("Archive"));
                    setup.pick(SetupSelection.Companion.capture(archive));
                    record(setup, SetupStep.Archive, window);
                    if (!archive.equals(setup.getState().getValue().getArchive().getPath())) throw new AssertionError();
                    setup.next(setup.getState().getValue(), false);
                    await(setup, SetupStep.Folders);
                    setup.pick(SetupSelection.Companion.capture(photos));
                    record(setup, SetupStep.Folders, window);
                    var choices = setup.getState().getValue().getFolders();
                    if (choices.size() != 1 || !photos.equals(choices.getFirst().getPath())) throw new AssertionError();
                    setup.next(setup.getState().getValue(), false);
                    record(setup, SetupStep.Done, window);
                    setup.next(setup.getState().getValue(), false);
                    record(setup, SetupStep.Feed, window);
                    result.complete(null);
                    EventQueue.invokeLater(() -> window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING)));
                } catch (Throwable failure) {
                    failure.printStackTrace();
                    System.exit(1);
                }
            });
            Application_desktopKt.application(false, (app, composer, flags) -> {
                DesktopLibraryWindowKt.DesktopLibraryWindow(runtime, instance, runtime.getVideo(), false,
                        () -> { app.exitApplication(); return Unit.INSTANCE; }, composer, 0, 0);
                return Unit.INSTANCE;
            });
            result.get(5, TimeUnit.SECONDS);
        }
    }

    private static Frame window() throws Exception {
        for (int i = 0; i < 100; i++) {
            for (var frame : Frame.getFrames()) {
                if (frame.isShowing() && frame.getTitle().startsWith("Pixroost")) return frame;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Setup window missing");
    }

    private static void await(DesktopSetup setup, SetupStep expected) throws Exception {
        for (int i = 0; i < 120; i++) {
            var state = setup.getState().getValue();
            if (!state.getBusy() && state.getStep() == expected) return;
            Thread.sleep(100);
        }
        throw new AssertionError("Expected " + expected + ", got " + setup.getState().getValue());
    }

    private static void record(DesktopSetup setup, SetupStep step, Frame frame) throws Exception {
        await(setup, step);
        Thread.sleep(1000);
        EventQueue.invokeAndWait(() -> {
            try (var bitmap = Objects.requireNonNull(layer(frame)).screenshot();
                 var image = Image.Companion.makeFromBitmap(bitmap);
                 var data = image.encodeToData(EncodedImageFormat.PNG, 100, 6)) {
                Files.write(Path.of("desktop-setup-" + step + ".png"), data.getBytes());
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
        });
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
