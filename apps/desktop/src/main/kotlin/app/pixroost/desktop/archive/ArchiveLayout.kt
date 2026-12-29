package app.pixroost.desktop.archive

/** Settings and illustrative paths only. Incoming file names are not interpolated here. */
internal class ArchiveLayout private constructor(val kind: Kind, val template: String) {
    enum class Kind(val pattern: String) {
        YEAR_MONTH("{year}/{year}-{month}/{name}"),
        YEAR("{year}/{name}"),
        DEVICE("{device}/{year}-{month}/{name}"),
        CUSTOM(""),
    }

    fun example(): String = token.replace(template) { match ->
        examples.getValue(match.groupValues[1])
    }.replace('/', java.io.File.separatorChar)

    companion object {
        private const val TEMPLATE_LIMIT = 512
        private val token = Regex("""\{([^{}]+)}""")
        private val invalid = Regex("""[<>:"|?*{}\p{Cc}]""")
        private val reserved = Regex("""(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\..*)?""")
        private val variables = mapOf(
            "год" to "year",
            "месяц" to "month",
            "день" to "day",
            "устройство" to "device",
            "источник" to "source",
            "имя" to "name",
            "имя файла" to "name",
        )
        private val examples = mapOf(
            "year" to "2026",
            "month" to "05",
            "day" to "12",
            "device" to "Pixel 8",
            "source" to "Camera",
            "name" to "IMG_2041.HEIC",
        )

        val default = preset(Kind.YEAR_MONTH)

        fun preset(kind: Kind): ArchiveLayout {
            require(kind != Kind.CUSTOM)
            return ArchiveLayout(kind, kind.pattern)
        }

        /** Normalise separators and localised field names before storing a relative template. */
        fun custom(input: String): ArchiveLayout? {
            if (input.length > TEMPLATE_LIMIT) return null
            val pattern = token.replace(input.replace('\\', '/')) { match ->
                variables[match.groupValues[1]]?.let { "{$it}" } ?: match.value
            }
            return ArchiveLayout(Kind.CUSTOM, pattern).takeIf {
                pattern.length <= TEMPLATE_LIMIT && pattern.endsWith("{name}") &&
                    pattern.indexOf("{name}") == pattern.lastIndexOf("{name}") &&
                    pattern.split('/').all(::validPart)
            }
        }

        private fun validPart(part: String): Boolean {
            val sample = token.replace(part) { examples[it.groupValues[1]] ?: it.value }
            return sample.isNotBlank() && sample == sample.trim() && !sample.endsWith('.') &&
                !invalid.containsMatchIn(sample) && !reserved.matches(sample)
        }
    }
}
