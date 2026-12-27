package app.pixroost.sources.folder.data

/** Linux x86-64 ABI. O_PATH pins a namespace entry without opening a device or waiting on a FIFO. */
internal object LinuxVideoConstants {
    const val AT_FDCWD = -100
    const val PATH_NOFOLLOW_CLOEXEC = 0x200000 or 0x20000 or 0x80000
    const val READ_NONBLOCK_CLOEXEC = 0x800 or 0x80000
    const val DIRECTORY = 0x10000
    const val STATFS_BYTES = 120L
    const val EXT = 0xef53L
    const val XFS = 0x58465342L
    const val BTRFS = 0x9123683eL
    const val TMPFS = 0x01021994L
    const val F2FS = 0xf2f52010L
    const val EXFAT = 0x2011bab0L
    const val MSDOS = 0x4d44L
    const val NTFS = 0x5346544eL
    const val ACCESS_DENIED = 13
}
