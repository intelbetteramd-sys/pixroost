package app.pixroost.sources.folder.data

internal object ScanBenchmarkConstants {
    val sizes = listOf(50_000, 100_000)
    val percentages = listOf(0, 1)
    const val WARMUP_SIZE = 1_000
    const val DELTAS = 8
    const val SOURCE_ID = 1L
    const val REPORTS = "build/reports/scan-benchmark"
    const val READ_SIZE = 100
    const val SAMPLE_NANOS = 1_000_000L
    const val PERCENT_SCALE = 100
    const val EPOCH_SECONDS = 1_700_000_000L
    const val FILE_BYTES = 4_000_000L
}
