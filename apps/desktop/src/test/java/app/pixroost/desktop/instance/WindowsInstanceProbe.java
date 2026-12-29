package app.pixroost.desktop.instance;

public final class WindowsInstanceProbe {
    public static void main(String[] args) throws Exception {
        try (var owner = WindowsInstance.tryAcquire(args[0])) {
            if (owner == null) throw new IllegalStateException("Unexpected contention");
            long start = System.nanoTime();
            if (owner.awaitSignal(100) != WindowsInstance.Signal.NONE) {
                throw new IllegalStateException("Unexpected signal");
            }
            // Allow for Windows timer granularity while catching a non-blocking poll.
            if (System.nanoTime() - start < 50_000_000L) throw new IllegalStateException("Returned too early");
            System.out.println("ready");
            // Let the parent queue both signals before the first wait.
            int command;
            while ((command = System.in.read()) != -1 && command != 'c') {
                System.out.println(owner.awaitSignal(command == 'w' ? 20_000 : 0));
            }
            if (command == -1) return;
        }
        System.out.println("closed");
        System.in.read(); // Keep the JVM alive to distinguish close from process exit.
    }
}
