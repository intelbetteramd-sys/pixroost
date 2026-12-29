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

## Просмотр на ПК

В обычной сборке пока доступны [сведения о видео](desktop-windows-ru-details.png).
Пакет с разрешённым движком ещё не выпущен. Для проверки [интеграции](../../../tech/desktop-video.md)
используется отдельная тестовая установка и синтетическая шкала времени MP4.

Снимки области приложения в Windows, светлая тема, стандартный текст.
Русский интерфейс проверен в окне 1100×740, английский — 600×440 с масштабом Java2D 150%.

- [Перемотка на паузе](desktop-windows-ru-seek.png) и [фокус ползунка](desktop-windows-ru-slider.png).
- [Сведения рядом с роликом](desktop-windows-ru-where.png) и [возврат к плитке](desktop-windows-ru-focus.png).
- [Перенос имени в небольшом окне](desktop-windows-en-dpi.png).

Образцы из тестов Compose с нарисованным кадром и тестовыми метаданными
создаёт `DesktopVideoVisualTest`. Весь набор сохраняется в
`shared/feature/library/build/reports/desktop-video-screenshots/`.

- Русский, текст 200% — [светлая тема](desktop-compose-light-ru-200.png) и [тёмная тема](desktop-compose-dark-ru-200.png).
- Английский, тёмная тема — [видео при 100%](desktop-compose-dark-en-100.png) и
  [панель без движка при 200%](desktop-compose-dark-en-200.png).
