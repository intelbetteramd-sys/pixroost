package app.pixroost.library.data

internal fun parseReportedHex(value: String?, length: Int): ByteArray? =
    value?.takeIf { it.length == length && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }
        ?.hexToByteArray()
