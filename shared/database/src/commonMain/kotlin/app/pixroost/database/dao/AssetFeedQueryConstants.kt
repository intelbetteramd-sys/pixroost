package app.pixroost.database.dao

/** Separate ranges let SQLite seek the capture-time/ID index without scanning earlier feed positions. */
internal object AssetFeedQueryConstants {
    private const val PRESENT_COPY = """
        SELECT 1 FROM instance
        JOIN source ON source.id = instance.source_id
        WHERE instance.asset_id = asset.id AND instance.state = 'PRESENT'
            AND instance.is_accessible = 1 AND source.status != 'DISABLED'
    """
    private const val COMPUTER_KINDS = "('LOCAL_FOLDER', 'PIXROOST_ARCHIVE')"
    private const val LOCAL_KINDS = "('DEVICE_GALLERY', 'LOCAL_FOLDER', 'PIXROOST_ARCHIVE', 'GOOGLE_TAKEOUT')"
    private const val CLOUD_KINDS = "('YANDEX_DISK', 'DROPBOX', 'ONEDRIVE', 'WEBDAV', 'GOOGLE_PHOTOS_PICKER')"

    private const val MATCHING_ASSET = """
        EXISTS ($PRESENT_COPY)
        AND CASE :filter
            WHEN 'ALL' THEN 1
            WHEN 'NOT_ON_COMPUTER' THEN NOT EXISTS ($PRESENT_COPY AND source.kind IN $COMPUTER_KINDS)
            WHEN 'CLOUD_ONLY' THEN EXISTS ($PRESENT_COPY AND source.kind IN $CLOUD_KINDS)
                AND NOT EXISTS ($PRESENT_COPY AND source.kind IN $LOCAL_KINDS)
            WHEN 'VIDEOS' THEN asset.media_type = 'VIDEO'
            WHEN 'AT_SOURCE' THEN EXISTS ($PRESENT_COPY AND instance.source_id = :sourceId)
            ELSE 0
        END
    """
    private const val ORDER_AND_LIMIT = " ORDER BY taken_at DESC, asset.id DESC LIMIT :limit"
    private const val DATED_BEFORE_RANGE = "taken_at < :beforeTakenAt"
    private const val UNDATED_RANGE = "taken_at IS NULL"
    private const val POSITION = "SELECT asset.id AS assetId, taken_at AS takenAt FROM asset WHERE "
    private const val FIRST_POSITION = " ORDER BY taken_at DESC, asset.id DESC LIMIT 1"

    const val FIRST_PAGE = "SELECT asset.* FROM asset WHERE " + MATCHING_ASSET + ORDER_AND_LIMIT
    const val SAME_DATE_AFTER = """
        SELECT asset.* FROM asset
        WHERE taken_at = :afterTakenAt AND asset.id < :afterId
        AND
    """ + MATCHING_ASSET + ORDER_AND_LIMIT
    const val DATED_BEFORE =
        "SELECT asset.* FROM asset WHERE $DATED_BEFORE_RANGE AND " + MATCHING_ASSET + ORDER_AND_LIMIT
    const val UNDATED_PAGE =
        "SELECT asset.* FROM asset WHERE $UNDATED_RANGE AND " + MATCHING_ASSET + ORDER_AND_LIMIT
    const val UNDATED_AFTER =
        "SELECT asset.* FROM asset WHERE $UNDATED_RANGE AND asset.id < :afterId AND " + MATCHING_ASSET + ORDER_AND_LIMIT

    const val NEWEST_DATED = POSITION + "taken_at IS NOT NULL AND " + MATCHING_ASSET + FIRST_POSITION
    const val NEWEST_DATED_BEFORE =
        POSITION + "$DATED_BEFORE_RANGE AND " + MATCHING_ASSET + FIRST_POSITION
    const val COUNT_IN_RANGE =
        "SELECT COUNT(*) FROM asset WHERE taken_at >= :startTakenAt AND taken_at <= :throughTakenAt AND " +
            MATCHING_ASSET
    const val UNDATED_SUMMARY =
        "SELECT COUNT(*) AS itemCount, MAX(asset.id) AS newestAssetId, " +
            "COALESCE(SUM(CASE WHEN media_type = 'VIDEO' THEN 1 ELSE 0 END), 0) AS videoCount " +
            "FROM asset WHERE $UNDATED_RANGE AND " +
            MATCHING_ASSET
    const val COUNTS_IN_RANGE =
        "SELECT COUNT(*) AS totalCount, " +
            "COALESCE(SUM(CASE WHEN media_type = 'VIDEO' THEN 1 ELSE 0 END), 0) AS videoCount " +
            "FROM asset WHERE taken_at >= :startTakenAt AND taken_at <= :throughTakenAt AND " + MATCHING_ASSET
}
