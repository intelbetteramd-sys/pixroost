package app.pixroost.feature.library.data

import app.pixroost.library.data.LibraryRepository
import app.pixroost.library.domain.model.LibraryAssetDetails
import kotlinx.coroutines.flow.Flow

/** Provides the library feature with the repository's read-only details. */
class RepositoryLibraryDetailsDataSource(private val repository: LibraryRepository) : LibraryDetailsDataSource {
    override fun observeDetails(assetId: Long): Flow<LibraryAssetDetails?> = repository.observeDetails(assetId)
}
