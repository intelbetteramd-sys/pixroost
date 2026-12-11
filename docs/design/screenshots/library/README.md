# Лента: тестовые снимки Compose

Снимки созданы `LibraryVisualCaptureTest` из `:shared:feature:library`.
Это настоящий `LibraryScreen` с `LibraryThumbnail` и `PreviewImageLoader`; вместо личных фотографий
используются тестовые рисунки из утверждённого макета `feed.html`.
Источники, даты, счётчики и связи копий в этих сценах также тестовые.

- `library-phone-light.png`, `library-phone-dark.png` — мобильная тема, 400×850.
- `library-desktop-light.png`, `library-desktop-dark.png` — desktop, 1280×820.
- `library-phone-light-en-200.png` — английский интерфейс, масштаб текста 200%.
- `library-desktop-light-videos.png` — фильтр видео, в том числе неизвестная дата.

Тест ожидает загрузки превью и появления изображения в каждой полностью видимой карточке.
PNG записываются в `shared/feature/library/build/reports/feed-screenshots/`.
Снимки показывают содержимое ленты; системные панели Android и оболочка навигации сюда не входят.
Они не заменяют проверки разрешений, файловой системы и плавности на настоящем устройстве.
