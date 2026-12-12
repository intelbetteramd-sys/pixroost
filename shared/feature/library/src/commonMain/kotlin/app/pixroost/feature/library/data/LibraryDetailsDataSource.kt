package app.pixroost.feature.library.data

import app.pixroost.library.domain.model.LibraryAssetDetails
import kotlinx.coroutines.flow.Flow

/** Observes the indexed metadata and copies of a selected asset. */
fun interface LibraryDetailsDataSource {
    /** Emits the current details and subsequent changes, or null when the asset is absent. */
    fun observeDetails(assetId: Long): Flow<LibraryAssetDetails?>
}
