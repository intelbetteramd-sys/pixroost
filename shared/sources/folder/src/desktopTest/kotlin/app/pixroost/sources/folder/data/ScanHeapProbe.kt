package app.pixroost.sources.folder.data

import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.LockSupport
import kotlin.concurrent.thread

/** Sample whole-heap usage together, since individual memory pool peaks can occur at different times. */
internal class ScanHeapProbe : AutoCloseable {
    private val highWater = AtomicLong(used())
    private val sampler = thread(isDaemon = true, name = "scan-heap") {
        while (!Thread.currentThread().isInterrupted) {
            sample()
            LockSupport.parkNanos(ScanBenchmarkConstants.SAMPLE_NANOS)
        }
    }

    fun sample(): Long = highWater.accumulateAndGet(used(), ::maxOf)

    override fun close() {
        sampler.interrupt()
        sampler.join()
    }

    companion object {
        private fun used(): Long = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }

        // The opt-in heap benchmark estimates retained memory after a collection, not allocation volume.
        @Suppress("ExplicitGarbageCollectionCall")
        fun afterGc(): Long {
            System.gc()
            return used()
        }
    }
}
