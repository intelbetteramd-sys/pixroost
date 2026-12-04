package app.pixroost.database.dao

/** Separate ranges let SQLite seek the capture-time/ID index without scanning earlier feed positions. */
internal object AssetFeedQueryConstants {
    private const val VISIBLE_COPY = """
        EXISTS (
            SELECT 1 FROM instance
            JOIN source ON source.id = instance.source_id
            WHERE instance.asset_id = asset.id AND instance.state = 'PRESENT' AND source.status != 'DISABLED'
        )
    """
    private const val ORDER_AND_LIMIT = " ORDER BY taken_at DESC, asset.id DESC LIMIT :limit"

    const val FIRST_PAGE = "SELECT asset.* FROM asset WHERE " + VISIBLE_COPY + ORDER_AND_LIMIT

    const val SAME_DATE_AFTER = """
        SELECT asset.* FROM asset
        WHERE taken_at = :afterTakenAt AND asset.id < :afterId
        AND
    """ + VISIBLE_COPY + ORDER_AND_LIMIT

    const val DATED_BEFORE = """
        SELECT asset.* FROM asset
        WHERE taken_at < :beforeTakenAt
        AND
    """ + VISIBLE_COPY + ORDER_AND_LIMIT

    const val UNDATED_PAGE = "SELECT asset.* FROM asset WHERE taken_at IS NULL AND " + VISIBLE_COPY + ORDER_AND_LIMIT

    const val UNDATED_AFTER = """
        SELECT asset.* FROM asset
        WHERE taken_at IS NULL AND asset.id < :afterId
        AND
    """ + VISIBLE_COPY + ORDER_AND_LIMIT
}
