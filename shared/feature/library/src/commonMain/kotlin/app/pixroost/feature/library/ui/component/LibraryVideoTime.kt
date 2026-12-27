package app.pixroost.feature.library.ui.component

import kotlin.time.Duration.Companion.milliseconds

internal fun libraryVideoTime(ms: Long?): String = ms?.coerceAtLeast(0)?.milliseconds
    ?.toComponents { hours, minutes, seconds, _ ->
        val clock = "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
        if (hours > 0) "$hours:$clock" else clock
    } ?: "--:--"
