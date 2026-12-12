package app.pixroost.feature.library.ui.component

import androidx.compose.runtime.Composable
import app.pixroost.feature.library.resources.Res
import app.pixroost.feature.library.resources.where_access_limited
import app.pixroost.feature.library.resources.where_available
import app.pixroost.feature.library.resources.where_bytes
import app.pixroost.feature.library.resources.where_kib
import app.pixroost.feature.library.resources.where_mib
import app.pixroost.feature.library.resources.where_missing
import app.pixroost.feature.library.resources.where_original
import app.pixroost.feature.library.resources.where_quality_unknown
import app.pixroost.feature.library.resources.where_reduced
import app.pixroost.feature.library.resources.where_size_unknown
import app.pixroost.feature.library.resources.where_source_unavailable
import app.pixroost.feature.library.resources.where_trashed
import app.pixroost.library.domain.model.LibraryCopyAvailability
import app.pixroost.library.domain.model.LibraryCopyQuality
import org.jetbrains.compose.resources.stringResource

internal object LibraryCopyLabels {
    @Composable
    fun quality(value: LibraryCopyQuality): String = stringResource(
        when (value) {
            LibraryCopyQuality.Original -> Res.string.where_original
            LibraryCopyQuality.Reduced -> Res.string.where_reduced
            LibraryCopyQuality.Unknown -> Res.string.where_quality_unknown
        },
    )

    @Composable
    fun availability(value: LibraryCopyAvailability): String = stringResource(
        when (value) {
            LibraryCopyAvailability.Available -> Res.string.where_available
            LibraryCopyAvailability.Inaccessible -> Res.string.where_access_limited
            LibraryCopyAvailability.SourceUnavailable -> Res.string.where_source_unavailable
            LibraryCopyAvailability.Missing -> Res.string.where_missing
            LibraryCopyAvailability.Trashed -> Res.string.where_trashed
        },
    )

    @Composable
    fun size(bytes: Long?): String = when {
        bytes == null || bytes < 0 -> stringResource(Res.string.where_size_unknown)
        bytes < LibraryDetailsConstants.BYTES_PER_KIB -> stringResource(Res.string.where_bytes, bytes)
        bytes < LibraryDetailsConstants.BYTES_PER_MIB -> scaledSize(bytes, LibraryDetailsConstants.BYTES_PER_KIB, false)
        else -> scaledSize(bytes, LibraryDetailsConstants.BYTES_PER_MIB, true)
    }

    @Composable
    private fun scaledSize(bytes: Long, divisor: Long, megabytes: Boolean): String {
        val whole = bytes / divisor
        val decimal = bytes % divisor * LibraryDetailsConstants.SIZE_DECIMAL_BASE / divisor
        return stringResource(if (megabytes) Res.string.where_mib else Res.string.where_kib, whole, decimal)
    }
}
