package app.pixroost.app.ui.firstrun

/** Copy checked against the first-run implementation and its RU/EN resources. */
internal object FirstRunExpectedText {
    fun error(language: String, step: FirstRunStep): String = if (step == FirstRunStep.Settings ||
        step == FirstRunStep.Limited
    ) {
        if (language == "ru") {
            "Не удалось открыть настройки. Откройте настройки приложения Pixroost вручную."
        } else {
            "Couldn’t open settings. Open the Pixroost app settings manually."
        }
    } else {
        if (language == "ru") {
            "Не удалось открыть запрос доступа. Попробуйте ещё раз."
        } else {
            "Couldn’t open the permission dialog. Try again."
        }
    }

    fun labels(language: String, step: FirstRunStep): Pair<String, String> = if (language == "ru") {
        when (step) {
            FirstRunStep.Welcome -> "Галерея в одной ленте" to "Начать"
            FirstRunStep.Access -> "Доступ к фото" to "Разрешить доступ"
            FirstRunStep.Limited -> "Видна только часть галереи" to "Далее"
            FirstRunStep.Denied -> "Нет доступа к фото" to "Повторить запрос"
            FirstRunStep.Settings -> "Доступ через настройки" to "Открыть настройки"
        }
    } else {
        when (step) {
            FirstRunStep.Welcome -> "Your gallery in one feed" to "Get started"
            FirstRunStep.Access -> "Photo access" to "Allow access"
            FirstRunStep.Limited -> "Only part of your gallery is visible" to "Next"
            FirstRunStep.Denied -> "No photo access" to "Try again"
            FirstRunStep.Settings -> "Allow access in settings" to "Open settings"
        }
    }

    fun secondary(language: String, step: FirstRunStep): String = if (step == FirstRunStep.Limited) {
        if (language == "ru") "Открыть доступ ко всем" else "Allow access to all"
    } else {
        if (language == "ru") "Продолжить без доступа" else "Continue without access"
    }

    fun permissionPath(language: String, group: GalleryPermissionGroup): String = if (language == "ru") {
        when (group) {
            GalleryPermissionGroup.Storage -> "Разрешения → Хранилище"
            GalleryPermissionGroup.FilesAndMedia -> "Разрешения → Файлы и медиа"
            GalleryPermissionGroup.PhotosAndVideos -> "Разрешения → Фото и видео"
        }
    } else {
        when (group) {
            GalleryPermissionGroup.Storage -> "Permissions → Storage"
            GalleryPermissionGroup.FilesAndMedia -> "Permissions → Files and media"
            GalleryPermissionGroup.PhotosAndVideos -> "Permissions → Photos and videos"
        }
    }

    fun selection(language: String): String = if (language == "ru") {
        "Можно выбрать отдельные фото и видео. Только они попадут в ленту."
    } else {
        "You can select individual photos and videos. Only those will appear in the feed."
    }

    fun limitedBody(language: String, partial: PartialGalleryAccess): String {
        val ru = language == "ru"
        return when (partial) {
            PartialGalleryAccess.Selected -> if (ru) {
                "В ленту попадут только выбранные вами фото и видео."
            } else {
                "Only the photos and videos you selected will appear in the feed."
            }

            PartialGalleryAccess.Photos -> if (ru) {
                "В ленте будут все фото. Доступ к видео закрыт."
            } else {
                "The feed will show all photos. Videos are not accessible."
            }

            PartialGalleryAccess.Videos -> if (ru) {
                "В ленте будут все видео. Доступ к фото закрыт."
            } else {
                "The feed will show all videos. Photos are not accessible."
            }

            PartialGalleryAccess.PhotosAndSelectedVideos -> if (ru) {
                "В ленте будут все фото и только выбранные видео."
            } else {
                "The feed will show all photos and only the videos you selected."
            }

            PartialGalleryAccess.VideosAndSelectedPhotos -> if (ru) {
                "В ленте будут все видео и только выбранные фото."
            } else {
                "The feed will show all videos and only the photos you selected."
            }
        }
    }
}
