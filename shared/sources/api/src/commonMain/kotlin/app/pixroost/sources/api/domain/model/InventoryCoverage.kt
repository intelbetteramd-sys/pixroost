package app.pixroost.sources.api.domain.model

/** Whether an inventory can establish absence within the connected source's scope. */
enum class InventoryCoverage {
    COMPLETE,
    ACCESSIBLE_ONLY,
}
