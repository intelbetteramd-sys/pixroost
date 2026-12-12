package app.pixroost.feature.library.ui.component

import app.pixroost.library.domain.model.LibraryCopyDetails

internal object LibraryCopyOrder {
    fun sorted(copies: List<LibraryCopyDetails>): List<LibraryCopyDetails> = copies.sortedWith(
        compareBy<LibraryCopyDetails> { LibraryPlaceOrder.rank(it.sourceKind) }
            .thenBy { it.sourceId }.thenBy { it.instanceId },
    )
}
