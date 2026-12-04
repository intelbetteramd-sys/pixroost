package app.pixroost.library.domain

internal fun validatePageSize(pageSize: Int) {
    require(pageSize in 1..LibraryConstants.MAX_PAGE_SIZE) {
        "Page size must be between 1 and ${LibraryConstants.MAX_PAGE_SIZE}"
    }
}
