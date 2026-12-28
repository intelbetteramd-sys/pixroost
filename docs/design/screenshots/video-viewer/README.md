# Просмотр видео

`played.png`, `paused-android.png`, `details-android.png` и `android-200.png` сняты в приложении
на эмуляторе Android API 37.
Воспроизводится немой MP4/H.264, созданный генератором тестовой шкалы FFmpeg.
Карточка в «Где лежит» показывает отдельное системное превью.

Кадры `video-*.png` создаёт `LibraryVideoVisualCaptureTest` в Compose с тестовой иллюстрацией
на месте видеоповерхности. Проверяются размеры, масштаб текста, обе темы и языки,
длинные имена и состояние ошибок. Добавлены восемь кадров без даты с коротким именем ColorMotion.mp4 при 100% и 200%.
Весь набор в `shared/feature/library/build/reports/video-screenshots/`.

Проверка [#176](https://github.com/intelbetteramd-sys/pixroost/issues/176) сопоставляет
[паузу](paused-android.png), [воспроизведение](played.png) и [снимок с увеличенным текстом](android-200.png)
с [просмотром фото](../photo-viewer/README.md). Центр кнопки закрытия совпадает с серединой
первой строки заголовка независимо от переноса и наличия даты.
