# Технологический стек

Версии — актуальные на сентябрь 2026. Точные номера фиксируются в `gradle/libs.versions.toml`,
обновления идут через Dependabot.

## Основа

| Что | Выбор | Почему |
|---|---|---|
| Язык | **Kotlin 2.4.x** | один язык для всех платформ, сервера и сборки; поддержка Xcode 26 |
| Мультиплатформа | **Kotlin Multiplatform** | общий код для Android, iOS, JVM desktop ([ADR 0001](../architecture/adr/0001-kotlin-multiplatform-compose.md)) |
| UI | **Compose Multiplatform 1.12+** | один UI-код; стабилен на iOS с 1.8, общий `@Preview` и Hot Reload с 1.10, нативный ввод текста на iOS с 1.11 |
| Сборка | Gradle 9 + Kotlin DSL, version catalog, convention-плагины в `build-logic` | стандарт для KMP |
| Среда разработки | Android Studio или IntelliJ IDEA + плагин Kotlin Multiplatform, Xcode 26 | запуск и отладка iOS из IDE на Mac |

## Библиотеки

| Задача | Выбор | Альтернатива |
|---|---|---|
| Асинхронность | kotlinx.coroutines 1.11 + Flow; диспетчеры берём через `DispatcherProvider`, в тестах — один тестовый | — |
| Сериализация | kotlinx.serialization (JSON) | — |
| Сеть (клиент) | **Ktor Client 3** (OkHttp на Android и desktop, Darwin на iOS) | — |
| Сеть (сервер приёма на ПК, relay) | **Ktor Server 3**, движок Netty (проверено в S-03) | — |
| Локальная БД | **Room 3.0.3** (KSP 2.3.12, `BundledSQLiteDriver`, androidx.sqlite 2.7.1) + Paging 3 (в шаге ленты) ([ADR 0010](../architecture/adr/0010-room3.md)) | SQLDelight 2 |
| Настройки | DataStore (KMP) | multiplatform-settings |
| DI | **Koin 4** | Metro, kotlin-inject |
| Навигация | Navigation 3 (поддерживается в Compose Multiplatform с 1.10) | Decompose |
| ViewModel / жизненный цикл | androidx.lifecycle (KMP) | — |
| Загрузка изображений | **Coil 3** со своими загрузчиками для каждого источника | — |
| Видео | Media3 ExoPlayer (Android), AVPlayer (iOS), [libVLC 3 через FFM](../architecture/adr/0012-desktop-video.md) (ПК, реализация в #137) | VLCJ |
| Криптография | cryptography-kotlin (JDK, Apple, OpenSSL-провайдеры) | libsodium-kmp |
| TLS-сертификат ПК | самоподписанный ECDSA P-256, BouncyCastle (`bcpkix`) на JVM: в JDK нет API для создания сертификатов; телефон пиннит отпечаток (спайк S-03) | — |
| Работа с файлами | kotlinx-io 0.9.3 (потоковый контракт источников) | Okio |
| Логи | Kermit 2.2: только системный журнал, без удалённых писателей (правило приватности); минимальная важность задаётся при старте | — |
| QR: генерация | qrcode-kotlin | ZXing |
| QR: сканирование | CameraX + ZXing (Android), AVFoundation / VisionKit (iOS) | ML Kit — не берём: проприетарный, мешает F-Droid |
| Поиск устройств | mDNS: NsdManager (Android), Network.framework (iOS), JmDNS (desktop). Для развёрнутого подключения без правила брандмауэра — UDP-рассылка «кто тут?» на широковещательные адреса (S-04) | системная служба mDNS Windows (DNS-SD API) не понадобилась |
| OAuth | системный браузер + PKCE: Custom Tabs (`androidx.browser`, Android), `ASWebAuthenticationSession` (iOS), loopback-редирект на `HttpServer` из JDK (desktop). Общий код входа — на Ktor Client в `commonMain`, около 300 строк (спайк S-05) | AppAuth |
| Фоновая работа | WorkManager (Android), BGTaskScheduler + background URLSession (iOS) | — |
| Безопасное хранение | Keychain, Android Keystore (AES-GCM), DPAPI через JNA `Crypt32Util` (Windows), Secret Service (Linux). Не java-keyring: не обновляется с 2023 года, а Credential Manager держит не больше 2,5 КБ на запись | — |
| Perceptual hash | своя реализация pHash (DCT 32×32, 64 бита) на общем Kotlin; dHash отвергнут: на копиях другого размера заметно хуже ([S-06](../architecture/data-model.md#как-считаем-phash)) | — |

## Основа `shared/core`

Шаг 3.3 плана. Что лежит в модуле и почему так:

- **Ошибки и результат.** Свой `AppResult<T>` (`Success` / `Failure`) с типизированными `AppError`: сеть, вход,
  доступ, «не найдено», хранилище, неожиданная. Вместо `kotlin.Result`: ошибка типизирована и проверяется в `when`
  на полноту, UI по виду ошибки показывает разный текст. `appCatching { … }` превращает исключение в `Failure`, но
  `CancellationException` пробрасывает: иначе ломается структурная конкурентность.
- **Время.** Отдельный слой не нужен: в Kotlin 2.4 стабильны `kotlin.time.Clock` и `Instant`. Код принимает `Clock`
  параметром, в приложении — `Clock.System`, в тестах — фейк. Медиатека использует `kotlinx-datetime` для часовых поясов
  и календарных дат; моменты времени остаются `kotlin.time.Instant`.
- **Диспетчеры.** `DispatcherProvider` (`main`, `io`, `default`) и `DefaultDispatcherProvider`; прямой доступ к
  `Dispatchers.*` в прикладном коде не используем.
- **Логи.** `AppLogging.install(minSeverity)` один раз при старте приложения; в журнал не пишем токены, пути и имена
  файлов на уровнях INFO и выше.

## Основа `shared/database`

Шаг 3.5 плана. Модуль `:shared:database`, пакет `app.pixroost.database`:

- **Сущности и DAO** — в `commonMain`: `entity/` (по одному файлу на таблицу из [модели данных](../architecture/data-model.md)),
  `model/` (перечисления), `dao/`. База — `PixroostDatabase`, версия в `DatabaseConstants.VERSION`.
- **Сборка базы.** Платформа даёт билдер (`pixroostDatabaseBuilder(Context)` на Android, `(File)` на desktop,
  `(String)` на iOS), общий код донастраивает его в `applyPixroostDefaults(DispatcherProvider)`: `BundledSQLiteDriver`,
  WAL, миграции, диспетчер `io` для запросов. Android и desktop открывают базу в платформенном владельце
  ленты и передают содержимое через `PixroostRoot(feedContent = ...)`. `allModules` содержит ядро,
  платформу и оболочку; lifetime базы и источников задаёт владелец, а не композиция или глобальный singleton.
- **KSP** подключается отдельно к каждому таргету: `kspAndroid`, `kspDesktop`, `kspIosArm64`, `kspIosSimulatorArm64`.
- **Схема** экспортируется плагином `androidx.room3` в `shared/database/schemas/` и лежит в репозитории.
- **Тесты** — `desktopTest` на реальном файле SQLite во временной папке (тот же драйвер, что в приложении):
  запросы каждого DAO, каскады и внешние ключи, WAL, `MigrationTestHelper` для миграций.
- Лента использует keyset-пагинацию `AssetFeedDao` по `(taken_at, id)` и отдельные диапазоны неизвестных дат.
  `LibraryFeedDataSource` отделяет загрузку страниц от Compose. Paging 3 и `room3-paging` не подключены.

## Навигация и DI

Шаг 3.4 плана. Модуль `shared/app` (пакет `app.pixroost.app`) — оболочка приложения для Android, desktop и (позже) iOS.

- **Версии.** Koin 4.2.2 и Navigation 3 для Compose Multiplatform 1.2.0 (`org.jetbrains.androidx.navigation3:navigation3-ui`) —
  обе стабильные. Navigation 3 собран под Compose 1.10, с нашим 1.12 работает.
- **Koin.** Модуль на слой: `coreModule()` (в `shared/core`: диспетчеры, часы), `platformModule` (какой это тип
  устройства), `shellModule()` (разделы). Все собирает `allModules(platform)`; новый слой добавляет свой модуль в этот
  список. Модули — функции, а не `val`: объект модуля хранит синглтоны, и общий между контейнерами протёк бы.
  Запуск — `startPixroostKoin(platform)` один раз при старте, после настройки логов. `koin-android` не подключаем,
  пока Android-контекст не нужен ни одному модулю. Зависимости достаёт только `PixroostRoot` (точка входа для
  приложений); `PixroostApp(sections, platform)` принимает их параметрами, поэтому тесты и превью не требуют Koin.
- **Разделы.** Типизированные `AppDestination`: Лента, Хранилища, Уборка, Устройства, Архив, Настройки. `AppSections`
  задаёт состав: 4 основных на телефоне, 5 на ПК (добавляется «Архив»), «Настройки» — отдельно (верхняя панель на
  телефоне, конец rail и панели на ПК). Названия — в `composeResources` модуля `shared/app` (`values` — английский,
  `values-ru` — русский).
- **Модель навигации.** `NavigationState` — обычный класс без типов Compose: `StateFlow` стека, `navigateTo`, `back`,
  `save`/`restore`. Так им сможет управлять и SwiftUI-оболочка iOS
  ([ADR 0009](../architecture/adr/0009-liquid-glass-native-navigation.md)). **Телефон:** «выход через главную» — стек
  `[Лента]`, `[Лента, раздел]`, а «Настройки» открываются поверх текущего раздела (`[Лента, Уборка, Настройки]`), «назад»
  возвращает на шаг. **ПК:** разделы равноправны, в стеке один, `back()` ничего не делает (иначе `Esc` в Compose Desktop
  переключал бы разделы на ленту). Навигация внутри раздела появится вместе с экранами.
- **Состояние разделов.** Подготовка [#112](https://github.com/intelbetteramd-sys/pixroost/issues/112) удерживает
  декорированные записи всех разделов, показывая только текущий стек. У каждого раздела свои сохранённое
  состояние и `ViewModelStore`; они переживают переключение раздела и изменение навигационного layout.
  Публичный `NavigationState` сохранён. Для iOS это также критерий успеха спайка S-08.
- **Вид.** На мобильных устройствах `NavigationStyle.forWindow` выбирает нижнюю панель при ширине меньше 600 dp
  и боковую (`RailLayout`) при ширине от 600 dp. На ПК всегда видна левая панель (`PaneLayout`).
  Если высоты хватает, «Настройки» остаются у нижнего края боковой панели. При переполнении прокручивается
  вся панель вместе с «Настройками», независимо от содержимого раздела. При переходе клавишей Tab
  Compose прокручивает панель до пункта с фокусом. При масштабе текста от 200% планшет использует `WideRail`.
  На телефоне при доступной высоте меньше 193 dp или при тексте от 200% и высоте меньше 280 dp
  заголовок занимает одну строку, подписи располагаются рядом со значками. Нижняя панель прокручивается
  по горизонтали. Высота измеряется после вертикальных системных отступов.
  Для порога 600 dp используется ширина всего окна, как и для сетки ленты. Боковые отступы
  применяются внутри выбранной компоновки.
- **Проверка навигации.** Модель проверяется в `commonTest`. Тесты `PixroostApp` на desktop запускают настоящий
  `NavDisplay`. `ShortWindowNavigationTest` проверяет обе платформы при 1280×820, 700×280 и 480×210 dp,
  в светлой и тёмной темах, на русском и английском языках, с текстом 100% и 200%. Снимки оболочки
  с заглушками «Лента» и «Настройки» сохраняются в `shared/app/build/reports/navigation-screenshots/`.
  Вручную пройти разделы вперёд и назад клавишами Tab и Shift+Tab, открыть «Настройки» через Enter.
  Повторить с экранным диктором и проверить, что он объявляет названия, роли и выбранную вкладку.
  Проверить прокрутку колесом и касанием, затем увеличить высоту окна и проверить положение «Настроек».
- **Состояние.** `rememberSaveable` хранит стек (ids через запятую): переживает поворот и смерть процесса на Android.
  Для предиктивного «назад» на Android 13–15 в манифесте включён `enableOnBackInvokedCallback`.
- **Уровень логов.** Android: флаг `FLAG_DEBUGGABLE` приложения (`BuildConfig` в AGP 9 выключен, а флаг ставит сам
  тип сборки): debug — Debug, release — Info. Desktop: системное свойство `pixroost.log.level` (`debug` или `info`),
  по умолчанию Info; для запуска из Gradle — `-Ppixroost.logLevel=debug`. Установщики собираются без свойства, поэтому
  у пользователя всегда Info; генерировать константу при сборке незачем.

## Итоги спайков Фазы 1

Что выбрали по результатам спайков S-02 – S-07 ([план, Фаза 1](../development-plan.md#фаза-1--каркас-и-спайки)).
Измерения, таблицы и ссылки на отчёты — в документах, на которые указывают строки. Новых ADR спайки не потребовали:
[ADR 0005](../architecture/adr/0005-lan-transport.md) подтверждён.

| Спайк | Что выбрали | Подробности |
|---|---|---|
| S-02, галерея Android | индекс MediaStore в нашей БД (полный проход при запуске и по сигналу, изменения по `GENERATION_MODIFIED` на Android 11+, удалённые сравнением ID), лента из БД через Paging 3; превью — `ContentResolver.loadThumbnail` через свой загрузчик Coil 3, оригиналы в сетке не декодируем. Постраничное чтение MediaStore не нужно | [отчёт #22](https://github.com/intelbetteramd-sys/pixroost/issues/22) |
| S-03, передача на ПК | Ktor Server (Netty) с самоподписанным ECDSA P-256 на ПК, Ktor Client (OkHttp) с пиннингом отпечатка на Android, докачка в духе tus с идентификатором загрузки SHA-256 | [ADR 0005](../architecture/adr/0005-lan-transport.md#итоги-спайка), [передача](../architecture/devices-and-transfer.md#что-показал-спайк-s-03) |
| S-04, поиск ПК | основной путь — прямой (mDNS и HTTPS-сервер на ПК, нужно правило брандмауэра), запасной — развёрнутый (рассылка и соединение от ПК); с VPN не работает ни один | [путь соединения](../architecture/devices-and-transfer.md#путь-соединения) |
| S-05, вход в облака | системный браузер и PKCE на своём коде поверх Ktor Client в `commonMain`, без AppAuth и без секретов в коде (кроме секрета Google Desktop-клиента, который Google секретом не считает; сборка подставит его из секретов CI, в репозитории его нет; в CI он пока не подключён). Android: Custom Tabs и своя схема; ПК: loopback-редирект. Яндекс Диск, Dropbox, Google Photos Picker, OneDrive проверены на Android 12 и Windows 11. Токены — Android Keystore (AES-GCM) и DPAPI. Начатый вход и сессию Picker храним и продолжаем после перезапуска: MIUI выгружает приложение, пока открыт браузер | [облака](../product/sources.md), [правило уборки для общих папок Яндекса](../architecture/adr/0011-cleanup-safety-rule.md) |
| S-06, похожие фото | pHash (DCT 32×32, 64 бита, сжатие по площади), только по изображению всего кадра: пропорции превью сверяем с оригиналом и при расхождении больше 1 % декодируем оригинал до ~512 px | [data-model](../architecture/data-model.md#как-считаем-phash) |
| S-07, установщик Windows | Microsoft Store (MSIX) — основной канал; `.exe` на Inno Setup — сайт и GitHub Releases; `.msi` только для корпоративной раздачи. Правило брандмауэра для всех профилей сети ставит установщик; для релизного установщика — мьютекс приложения вместо `taskkill` из спайка ([порядок остановки](../release/distribution.md#windows)) | [distribution](../release/distribution.md#windows) |

Не проверено и вынесено в следующие шаги:

- iPhone: фоновая `URLSession` с пиннингом, Bonjour и запрос доступа к локальной сети (S-03; ждёт Mac, [#37](https://github.com/intelbetteramd-sys/pixroost/issues/37)).
- Скорость передачи: в сети спайка 4–5 МБ/с, оба устройства на Wi-Fi; цель ≥ 20 МБ/с не проверена.
- Системный диалог частичного доступа Android 14+ на устройстве: алгоритм и проверки разрешений
  покрыты тестами коннектора в [шаге 3.7](android-gallery.md), подключение UI ещё впереди.
  Превью на Android 8–9 реализованы в [шаге 3.10](previews.md); проверка на реальном устройстве — после подключения ленты.
- pHash: ориентация EXIF на телефонах, где она записана, копии HEIC → JPEG, iPhone (S-06).
- Установка `.msi`; повторная проверка обновления и удаления `.exe` при запущенном приложении в сборке спайка (`taskkill`; пункт 3.4 в #83). Мьютекс нужен только релизному установщику. Решение
  это не меняет.

## Качество

| Что | Инструмент |
|---|---|
| Тесты | kotlin.test, Turbine (Flow), kotlinx-coroutines-test |
| UI-тесты | Compose UI testing (multiplatform) |
| Скриншот-тесты компонентов | Roborazzi на desktop (JVM): Compose Desktop рисует через Skia, как и Android с iOS; эталоны записаны на Linux CI |
| E2E на мобильных | Maestro |
| Стиль и анализ | ktlint (через Spotless), detekt |
| Покрытие | Kover |
| Безопасность | CodeQL, Dependabot, Gradle dependency verification |

## Desktop

| Что | Выбор |
|---|---|
| UI | Compose for Desktop (JVM 25, встроенная JRE) |
| Упаковка | Compose `createDistributable` (образ приложения) + jpackage: `.dmg` (macOS), `.deb` (Linux). Windows: `.exe` на Inno Setup (сайт), MSIX собираем сами (`makeappx` из Windows SDK по своему `AppxManifest.xml`); `.msi` через jpackage со своим `main.wxs` — только для корпоративной раздачи ([S-07](https://github.com/intelbetteramd-sys/pixroost/issues/27)) |
| Подпись macOS | Developer ID + нотаризация (`notarytool`) |
| Microsoft Store | MSIX (в Compose такого формата нет, сборка скриптом), подпись выполняет Microsoft |
| Трей / строка меню | Окно Compose и [AWT `SystemTray`](folder-source.md#окно-и-трей) на Windows и Linux, чтобы обрабатывать отказ регистрации значка; на macOS — `NSStatusItem` с панелью на SwiftUI |
| Автозапуск | LaunchAgent (macOS); Windows: ключ `HKCU\…\Run`, который приложение пишет само при первом запуске, для `.exe`; `windows.startupTask` для MSIX (переключатель реестра там не работает) |
| Горячая перезагрузка UI | Compose Hot Reload |

## Сервер (v1.1, relay)

Kotlin + Ktor Server, Docker, без базы данных. См. [backend.md](../architecture/backend.md).

## Сайт

Статический лендинг (Astro или аналог) на **GitHub Pages**. Выбор — на этапе дизайна.
Веб-приложение в будущем — Compose Multiplatform Web (Wasm), с общим кодом UI.

## Минимальные версии платформ

| Платформа | Минимум | Сборка |
|---|---|---|
| Android | API 26 (8.0) | target — последний API |
| iOS | 16 | Xcode 26+, iOS 26 SDK (обязательно для App Store с апреля 2026) |
| macOS | 12 | — |
| Windows | 10 64-bit | — |

## Что нужно для разработки

| Что | Зачем | Когда |
|---|---|---|
| **ПК на Windows + Android Studio** (плагин Kotlin Multiplatform) | общий код, Android, desktop-версия для Windows и Linux | сейчас |
| JDK 25 (LTS), через toolchain Gradle | Gradle, desktop; байткод Android — уровня 17 | сейчас |
| Android-телефон (или эмулятор) | отладка, реальная производительность, камера для QR | сейчас |
| Mac на Apple Silicon, 16+ ГБ ОЗУ | сборка iOS (Kotlin/Native) и macOS, Xcode, симулятор | есть, [трек Apple](../development-plan.md#трек-apple--параллельно-и-бесплатно) |
| iPhone | PhotoKit с iCloud, камера, производительность; установка с бесплатным Apple ID | есть |
| Apple Developer Program | TestFlight, App Store, нотаризация `.dmg` | этап «iOS и macOS», $99 в год |

На Windows Android Studio собирает и запускает Android- и desktop-версии; iOS-модули в проекте есть,
но собираются только на macOS (локально или на macOS-раннере GitHub Actions).

## iOS и macOS: что делаем на SwiftUI

Правило: интерфейс на Compose, а то, что Compose на iOS и Mac не умеет или делает хуже системы, — на SwiftUI.

- **iPhone и iPad:** навигация на SwiftUI (`TabView`, `NavigationStack`, `.toolbar`, `.sheet`) — так панели
  получают настоящий Liquid Glass. Экраны внутри — Compose через `ComposeUIViewController`.
- **macOS:** основное окно — Compose Desktop. Стекло окна, панель в строке меню и окно настроек — SwiftUI
  из Swift-библиотеки `apps/macos-native`, которую desktop-приложение вызывает через Foreign Function & Memory API.

Подробности и спайки — [ADR 0009](../architecture/adr/0009-liquid-glass-native-navigation.md).
