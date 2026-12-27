package app.pixroost.database.dao

/** Copy quality order is shared by the physical index and the visible feed. */
internal object InstanceBestCopyQueryConstants {
    private const val BEST = """
        SELECT copy.id FROM instance AS copy
        JOIN source ON source.id = copy.source_id
        WHERE copy.asset_id = asset.id AND copy.state = 'PRESENT' AND source.status != 'DISABLED'
    """
    private const val ORDER = """
        ORDER BY CASE copy.quality WHEN 'ORIGINAL' THEN 0 WHEN 'UNKNOWN' THEN 1 ELSE 2 END, copy.id
        LIMIT 1
    """
    private const val START = """
        SELECT instance.* FROM instance WHERE instance.id IN (
            SELECT ($BEST AND (:sourceId IS NULL OR copy.source_id = :sourceId)
    """
    private const val END = "$ORDER) FROM asset WHERE asset.id IN (:assetIds))"

    const val UPDATE_BEST = """
        UPDATE asset SET best_instance_id = ($BEST $ORDER)
        WHERE id IN (:assetIds) AND best_instance_id IS NOT ($BEST $ORDER)
    """
    const val PRESENT = START + END
    const val ACCESSIBLE = START + " AND copy.is_accessible = 1 " + END
}
