package app.pixroost.desktop.instance;

public final class WindowsInstanceProbe {
    public static void main(String[] args) throws Exception {
        try (var owner = WindowsInstance.tryAcquire(args[0])) {
            if (owner == null) throw new IllegalStateException("Unexpected contention");
            long start = System.nanoTime();
            if (owner.awaitQuit(100)) throw new IllegalStateException("Unexpected quit");
            // Allow for Windows timer granularity while catching a non-blocking poll.
            if (System.nanoTime() - start < 50_000_000L) throw new IllegalStateException("Returned too early");
            System.out.println("ready");
            if (!owner.awaitQuit(20_000)) throw new IllegalStateException("Quit timed out");
            System.out.println("received");
            if (System.in.read() == -1) return;
        }
        System.out.println("closed");
        System.in.read(); // Keep the JVM alive to distinguish close from process exit.
    }
}
