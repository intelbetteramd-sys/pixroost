package app.pixroost.app.ui.firstrun

internal object FirstRunTestConstants {
    const val WINDOW = "first-run-test-window"
    const val ROOT = "first-run-root"
    const val TITLE = "first-run-title"
    const val PRIMARY = "first-run-primary"
    const val SECONDARY = "first-run-secondary"
    const val ERROR = "first-run-error"
    const val REPORTS = "build/reports/first-run"

    // Sample combinations instead of multiplying every dimension into a full Cartesian matrix.
    val cases = buildList {
        for (language in listOf("ru", "en")) {
            for (dark in listOf(false, true)) {
                for (scale in listOf(1f, 2f)) {
                    add(FirstRunTestCase(if (dark.xor(scale == 2f)) 412 else 360, 800, language, dark, scale))
                }
            }
        }
        add(FirstRunTestCase(800, 360, "ru", false, 2f))
        add(FirstRunTestCase(800, 360, "en", true, 1f))
        add(FirstRunTestCase(800, 1024, "ru", true, 2f))
        add(FirstRunTestCase(800, 1024, "en", false, 1f))
    }
}
