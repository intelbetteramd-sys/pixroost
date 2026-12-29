package app.pixroost.desktop.archive

internal object ArchiveCloudConstants {
    const val MAX_INFO_BYTES = 64 * 1024
    const val MAX_LINKS = 40
    const val MOUNT_TYPE = 2
    val localFileSystems = setOf(
        "ext2", "ext3", "ext4", "xfs", "btrfs", "zfs", "f2fs", "bcachefs", "exfat", "vfat", "ntfs", "ntfs3",
        "tmpfs", "ramfs", "overlay", "rootfs",
    )
    val oneDriveVariables = listOf("OneDrive", "OneDriveConsumer", "OneDriveCommercial")
    val appDataVariables = listOf("LOCALAPPDATA", "APPDATA")
    val directories = mapOf(
        ArchiveCloud.ONEDRIVE to listOf("OneDrive"),
        ArchiveCloud.DROPBOX to listOf("Dropbox"),
        ArchiveCloud.YANDEX to listOf("YandexDisk", "Yandex.Disk", "Yandex Disk", "Яндекс.Диск", "Яндекс Диск"),
        ArchiveCloud.GOOGLE_DRIVE to listOf("Google Drive", "Google Диск", "GoogleDrive"),
        ArchiveCloud.MAIL_RU to listOf("Cloud Mail.Ru", "Облако Mail.Ru", "Mail.Ru Cloud", "CloudMailRu"),
        ArchiveCloud.ICLOUD to listOf("iCloudDrive", "iCloud Drive"),
    )
}
