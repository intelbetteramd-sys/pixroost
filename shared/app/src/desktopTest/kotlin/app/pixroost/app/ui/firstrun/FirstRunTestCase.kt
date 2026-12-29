package app.pixroost.app.ui.firstrun

internal data class FirstRunTestCase(
    val width: Int = 360,
    val height: Int = 800,
    val language: String = "ru",
    val dark: Boolean = false,
    val fontScale: Float = 1f,
) {
    val name: String
        get() = "${width}x$height-$language-${if (dark) "dark" else "light"}-${(fontScale * 100).toInt()}"
}
