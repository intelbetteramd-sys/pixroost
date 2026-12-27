# Просмотр видео

`played.png`, `paused-android.png` и `details-android.png` сняты в приложении на эмуляторе Android 37.
Воспроизводится немой MP4/H.264, созданный генератором тестовой шкалы FFmpeg.
Карточка в «Где лежит» показывает отдельное системное превью.

Кадры `video-*.png` создаёт `LibraryVideoVisualCaptureTest` в Compose с тестовой иллюстрацией
на месте видеоповерхности. Проверяются размеры, масштаб текста, обе темы и языки,
длинные имена и состояние ошибок. Весь набор в `shared/feature/library/build/reports/video-screenshots/`.
