# Конвенции разработки

Правила, по которым живёт репозиторий. Они короткие специально — чтобы их реально соблюдать.
Если правило мешает, его меняют через PR в этот файл, а не нарушают молча.

## Коротко

| Что | Правило | Пример |
|---|---|---|
| Ветка | `<тип>/<issue>-<описание>` | `feat/12-qr-pairing` |
| Коммит | [Conventional Commits](https://www.conventionalcommits.org/ru/v1.0.0/), на английском | `feat(devices): add QR pairing screen` |
| PR | заголовок = коммит, слияние через squash | `fix(ios): keep Live Photo pairs together` |
| Версия | [SemVer](https://semver.org/lang/ru/), тег `vX.Y.Z` | `v1.0.0`, `v1.1.0-beta.2` |
| Язык | документация — русский; код, комментарии, коммиты — английский | — |

---

## 1. Ветки

### Модель: trunk-based

- `main` — единственная долгоживущая ветка. Она **всегда собирается** и проходит CI.
- В `main` нельзя пушить напрямую — только через Pull Request (включается защитой ветки).
- Рабочие ветки — **короткие**: от нескольких часов до нескольких дней. Большую задачу режем на части
  и вливаем по кусочку (незаконченное прячем за feature-флагом).
- После слияния ветка удаляется (в настройках репозитория включено *Automatically delete head branches*).

### Имя ветки

```
<тип>/<номер-issue>-<краткое-описание>
```

- только строчная латиница, цифры и дефисы;
- номер issue — если задача заведена (желательно);
- описание — 2–5 слов по-английски, до ~50 символов всего.

| Тип | Когда | Пример |
|---|---|---|
| `feat/` | новая функциональность | `feat/12-qr-pairing` |
| `fix/` | исправление бага | `fix/34-ios-thumbnail-crash` |
| `docs/` | только документация | `docs/update-roadmap` |
| `design/` | дизайн-система, иконки, макеты в репо | `design/color-tokens` |
| `refactor/` | переработка без изменения поведения | `refactor/sources-interface` |
| `perf/` | производительность | `perf/grid-thumbnail-cache` |
| `test/` | только тесты | `test/dedupe-phash-cases` |
| `build/` | Gradle, зависимости, упаковка | `build/desktop-msi` |
| `ci/` | GitHub Actions | `ci/ios-testflight` |
| `chore/` | прочее обслуживание | `chore/update-gitignore` |
| `spike/` | прототип-исследование, **не вливается** в `main` как есть | `spike/ios-background-upload` |
| `release/` | стабилизация релиза (только если нужна) | `release/1.0.0` |
| `hotfix/` | срочное исправление выпущенной версии | `hotfix/1.0.1-crash-on-start` |

Для ИИ-агентов действует та же схема с номером подзадачи. Служебные ветки автоматизации — `dependabot/*` и `release-please--*`.
Их не переименовываем.

---

## 2. Коммиты

Используем [Conventional Commits 1.0.0](https://www.conventionalcommits.org/ru/v1.0.0/). Из этого формата
автоматически собираются CHANGELOG и номер следующей версии.

### Формат

```
<type>(<scope>)!: <subject>

<body>

<footer>
```

- **type** — тип изменения (таблица ниже), обязателен;
- **scope** — область (модуль или платформа), желателен;
- **!** — ставится, если изменение ломает совместимость;
- **subject** — что сделано, обязателен;
- **body** — зачем и как, по желанию;
- **footer** — ссылки на issue, `BREAKING CHANGE:`, соавторы.

### Типы

| type | Смысл | Влияние на версию |
|---|---|---|
| `feat` | новая возможность для пользователя | minor (`1.2.0 → 1.3.0`) |
| `fix` | исправление бага | patch (`1.2.0 → 1.2.1`) |
| `perf` | ускорение без изменения поведения | patch |
| `refactor` | переработка кода без изменения поведения | — |
| `docs` | документация | — |
| `design` | дизайн-система, иконки, стили | — |
| `test` | тесты | — |
| `build` | сборка, зависимости, упаковка | — |
| `ci` | CI/CD | — |
| `chore` | всё остальное служебное | — |
| `revert` | откат предыдущего коммита | зависит от откатываемого |

`!` после scope или футер `BREAKING CHANGE:` → **major** (`1.x → 2.0.0`).

### Области (scope)

Совпадают с модулями и платформами — см. [структуру проекта](../tech/project-structure.md).

| Группа | scope |
|---|---|
| Продуктовые модули | `library`, `sources`, `dedupe`, `devices`, `transfer`, `archive`, `cleanup`, `settings`, `onboarding` |
| Коннекторы | `yandex`, `dropbox`, `onedrive`, `gphotos`, `takeout`, `webdav`, `folder`, `gallery` |
| Основа | `core`, `db`, `ds` (дизайн-система), `platform` |
| Платформы | `android`, `ios`, `desktop`, `macos`, `windows`, `server`, `website` |
| Служебные | `deps`, `release`, `docs` |

Если изменение затрагивает много областей — scope можно не указывать.

### Правила для subject

- **по-английски, в повелительном наклонении**: `add`, `fix`, `remove`, а не `added`, `fixes`;
- с маленькой буквы, без точки в конце;
- вся первая строка — **не длиннее 72 символов**;
- отвечает на вопрос «что сделает этот коммит, если его применить?».

Тело (body) можно писать по-русски, если так понятнее. Строки переносим примерно на 72 символах.

### Футеры

| Футер | Когда |
|---|---|
| `Closes #12` | коммит/PR закрывает issue |
| `Refs #34` | связан с issue, но не закрывает |
| `BREAKING CHANGE: <что сломалось и как мигрировать>` | несовместимое изменение |
| `Co-authored-by: Имя <email>` | соавтор |

### Примеры

```
feat(devices): add QR pairing between phone and desktop

The desktop shows a one-time QR code; the phone scans it, pins the
desktop certificate and exchanges public keys.

Closes #12
```

```
fix(ios): keep Live Photo image and video together when sending
```

```
perf(library): cache decoded thumbnails on disk
```

```
feat(transfer)!: switch upload protocol to resumable chunks

BREAKING CHANGE: desktop apps older than 0.4.0 can't receive files
from this version. Update the desktop app first.
```

```
docs: describe branch and commit conventions
```

### Хорошие привычки

- Один коммит — одно логическое изменение. Форматирование отдельно от логики.
- В `main` не попадают `wip`, `fix typo`, `asdf`: при слиянии PR сжимается в один аккуратный коммит.
- Никогда не коммитим секреты: ключи, пароли, `local.properties`, `*.jks`, `*.p8`, `.env`
  (они уже в `.gitignore`). Если секрет утёк — сразу отзываем его, а не только удаляем из истории.

### Шаблон сообщения

В корне лежит [`.gitmessage`](../../.gitmessage) — подсказка формата прямо в редакторе коммита:

```bash
git config commit.template .gitmessage
```

---

## 3. Pull Request

- **Заголовок PR = будущий коммит** в формате Conventional Commits (его проверяет
  workflow [`pr-title`](../../.github/workflows/pr-title.yml)). При squash-слиянии заголовок становится
  сообщением коммита в `main`.
- Исключение одно: Dependabot пишет «Bump» с заглавной (`ci: Bump the actions group…`), проверка это пропускает.
  При слиянии такого PR можно исправить заголовок коммита на строчную букву.
- Описание — по [шаблону](../../.github/pull_request_template.md): что, зачем, как проверить, скриншоты для UI.
- Размер — желательно до ~400 изменённых строк. Большое — режем на несколько PR.
- Незаконченная работа — как **Draft PR**.
- Слияние — только **Squash and merge**, после зелёного CI.
- Поведение изменилось → в том же PR обновляем документацию в `docs/`.
- Архитектурное решение → в том же PR добавляем [ADR](../architecture/adr/README.md).

Для кода, подготовленного ИИ, применяем [независимое ревью](ai-development.md) с проверкой итогового коммита.

### Definition of Done

- [ ] Код собирается на всех затронутых платформах, CI зелёный.
- [ ] Новая логика покрыта тестами (общий код — обязательно).
- [ ] UI проверен на светлой и тёмной теме, на RU и EN, на телефоне и десктопе (если применимо).
- [ ] Строки интерфейса вынесены в ресурсы, нет захардкоженного текста.
- [ ] Доступность: у интерактивных элементов есть описания для скринридеров.
- [ ] Документация и CHANGELOG-заметка (через заголовок PR) актуальны.

---

## 4. Версии и релизы

- Нумерация по [SemVer](https://semver.org/lang/ru/): `MAJOR.MINOR.PATCH`.
- **Одна версия для всех приложений** (Android, iOS, desktop) — проще поддерживать и объяснять пользователям.
- Теги: `v1.0.0`. Предрелизы: `v1.0.0-alpha.1`, `v1.0.0-beta.3`, `v1.0.0-rc.1`.
- **Номер сборки** (Android `versionCode`, iOS `CFBundleVersion`) — монотонно растущее целое из CI,
  одинаковое для всех платформ одной сборки.
- До `1.0.0` версии имеют вид `0.x.y`: minor может ломать совместимость.
- `CHANGELOG.md` генерируется из коммитов (release-please, см. [CI/CD](../tech/ci-cd.md)), руками не правим.
- `release/x.y.z` создаём, только если нужна стабилизация параллельно с разработкой.
  Хотфикс: ветка `hotfix/x.y.z-...` от тега, PR в `main`, новый тег.

---

## 5. Issues, лейблы, вехи

- Всё, что больше пары часов работы, — заводим issue (шаблоны: баг / предложение).
- Крупные этапы — эпики-issue с чек-листами (по фазам [роадмапа](../roadmap.md)).
- Вехи (Milestones) = версии с названием этапа: `v0.1 — Ядро и лента`, …, `v1.0 — Первый релиз`
  (список — в [настройке репозитория](repository-setup.md#9-вехи)).

Полный список с цветами и описаниями — в [`.github/labels.yml`](../../.github/labels.yml)
(лейблы создаются автоматически, см. [настройку репозитория](repository-setup.md#8-лейблы)).

| Группа | Лейблы |
|---|---|
| Тип | `bug`, `enhancement`, `documentation`, `design`, `spike`, `tech-debt`, `epic` |
| Платформа | `platform:android`, `platform:ios`, `platform:desktop`, `platform:web` |
| Область | `area:sources`, `area:dedupe`, `area:transfer`, `area:ui` |
| Приоритет | `P0` (блокер), `P1`, `P2`, `P3` |
| Прочее | `good first issue`, `help wanted`, `blocked`, `question`, `dependencies` |

---

## 6. Код

Правила опираются на официальные руководства. Где у проекта своё правило, это сказано явно.

| Руководство | О чём |
|---|---|
| [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html) | стиль, имена, организация файлов |
| [Android Kotlin style guide](https://developer.android.com/kotlin/style-guide) | имена, KDoc |
| [Compose API guidelines](https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-api-guidelines.md) и [для компонентов](https://github.com/androidx/androidx/blob/androidx-main/compose/docs/compose-component-api-guidelines.md) | composable-функции, `Modifier`, параметры, состояние |
| [Рекомендации по архитектуре Android](https://developer.android.com/topic/architecture/recommendations) | слои, `UiState`, ViewModel, репозитории, сценарии |
| [Kotlin Multiplatform](https://kotlinlang.org/docs/multiplatform/multiplatform-expect-actual.html) | наборы исходников, `expect`/`actual` |
| [Swift API Design Guidelines](https://www.swift.org/documentation/api-design-guidelines/) | Swift-код оболочки iOS |

### Kotlin

- Автоформат — ktlint, анализ — detekt, оба в CI. Отступ 4 пробела, trailing commas разрешены.
- Длина строки — до 120 символов, а не 100, как в Android style guide: проект мультиплатформенный и следует
  стилю Kotlin, в котором нет жёсткого предела.
- Пакеты: `app.pixroost.<модуль>[.<подмодуль>]`, например `app.pixroost.sources.yandex`.
- Классы — существительные, функции — глаголы. Слова `Manager`, `Wrapper`, `Util`, `Helper` в именах не используем:
  имя говорит, что делает код.
- Аббревиатуры пишутся как слова: `QrScanner`, `IosSwitch`, `loadHttpUrl`.
- Константы — `SCREAMING_SNAKE_CASE`; для строк и чисел — `const val`.
- Изменяемое состояние прячется за backing property: `private val _state` и публичный `state`.
- Видимость — минимально нужная. Публичный API модуля — с KDoc: первая фраза говорит, что это.
  Параметры описываем текстом, без `@param` и `@return`, если их смысл не очевиден.
- Комментарии в коде — по-английски и о том, **почему**, а не **что**.

### Файлы и пакеты

Правила проекта, строже Kotlin conventions: те разрешают несколько связанных объявлений в одном файле.
Так файлы остаются короткими, а нужный компонент находится по имени файла.

- **Одно верхнеуровневое объявление — один файл**, файл называется по нему: `LibraryScreen.kt`, `MediaCell.kt`,
  `LibraryUiState.kt`. Исключение — `@Preview`: он лежит `private` в файле своего компонента.
- **Экран** — одна screen-level composable в своём файле. Компоненты экрана — каждый в своём файле.
- **Вспомогательные функции** — в отдельных файлах, названных по содержанию: `NumberFormatting.kt`, `AppSettings.kt`.
  Файлы вида `Utils.kt` не заводим.
- **Константы** — в `object <Область>Constants` в файле `<Область>Constants.kt` рядом с кодом, который их использует:
  `MediaStoreConstants`, `UiConstants`. Значения по умолчанию публичного компонента дизайн-системы — в
  `object <Компонент>Defaults`, как принято в Compose: `MediaThumbnailDefaults`.
- **Пакеты внутри модуля — по слоям:**

  ```
  app/pixroost/feature/library/
  ├── data/           репозитории и источники данных
  ├── domain/         сценарии (…UseCase)
  └── ui/
      ├── LibraryScreen.kt
      ├── LibraryViewModel.kt
      ├── LibraryConstants.kt
      ├── component/  компоненты экрана
      └── model/      LibraryUiState и другие модели UI
  ```

- Код одной платформы — в её наборе исходников (`androidMain`, `iosMain`, `desktopMain`); файлы с `actual` —
  с суффиксом платформы: `PhotoLibrary.ios.kt`. Для платформенных реализаций сначала интерфейс и DI,
  `expect`/`actual` — для простых функций и `typealias`: так советует документация Kotlin Multiplatform.

### Compose

- Composable-функция, которая рисует и возвращает `Unit`, — существительное в `PascalCase`: `MediaGrid`.
  Функция, которая возвращает значение, — `camelCase`; если внутри `remember`, имя начинается с `remember`.
  Функция либо рисует, либо возвращает значение, но не то и другое.
- Параметры по порядку: обязательные → `modifier: Modifier = Modifier` → необязательные → завершающая лямбда
  `content`. `modifier` применяется один раз, к корневому элементу, первым в цепочке.
- Компоненты без собственного состояния, где это возможно: состояние и события приходят параметрами.
  В параметры не передаём `MutableState` и ViewModel; ViewModel знает только экран.
- Сильно разные варианты компонента — отдельные функции, как в Material: `PrimaryButton`, `TonalButton`.
- `CompositionLocal` — только для того, что нужно всему дереву, и с разумным значением по умолчанию.
- **Имена компонентов дизайн-системы** — по назначению, без префикса проекта: `SourceMark`, `MediaThumbnail`,
  `ArchiveStatus`. Если имя совпало бы с Material 3 (`Button`, `Badge`, `Switch`), уточняем роль:
  `PrimaryButton`, `StatusBadge`, `SettingSwitch`. Тема и её токены называются по приложению: `PixroostTheme`,
  `PixroostColors`, как принято в примерах Google.
- Эти правила проверяет [compose-rules](https://mrmans0n.github.io/compose-rules/) в составе ktlint.

### Архитектура

- Однонаправленный поток данных: ViewModel экрана отдаёт один `uiState: StateFlow<LibraryUiState>`, экран собирает
  его через `collectAsStateWithLifecycle`, действия пользователя — вызовы методов ViewModel. ViewModel не
  отправляет в UI «события»: всё, что UI должен показать, — часть состояния.
- Данные — только через репозитории. Реализация называется по способу: `OfflineFirstLibraryRepository`,
  `DefaultLibraryRepository`.
- Сценарии (use cases) — глагол, объект и `UseCase`: `FindDuplicatesUseCase`, `SendToDeviceUseCase`; вызываются
  через `operator fun invoke` и безопасны для главного потока.
- В тестах — фейки, а не моки: `FakeLibraryRepository`.

### Строки интерфейса

- Ресурсы Compose Multiplatform: `composeResources/values/strings.xml` и переводы в `values-<язык>/`.
- Имена — `snake_case` с префиксом экрана: `library_empty_title`, `cleanup_confirm_button`.
- В коде — `stringResource(Res.string.library_empty_title)`, вне composable — `getString(...)`.
  Аргументы — позиционные: `%1$d`, `%2$s`.
- Количества — только через `plurals` и `pluralStringResource`: в русском нужны формы one, few, many, other.

### Проверки кода

Все проверки настроены в корневом `build.gradle.kts` и охватывают весь репозиторий: новый модуль
проверяется без дополнительной настройки. На Windows вместо `./gradlew` — `.\gradlew`.

| Команда | Что делает |
|---|---|
| `./gradlew check` | всё сразу: форматирование, detekt, тесты, Android lint. Запускать перед пушем |
| `./gradlew spotlessApply` | исправляет форматирование во всех `.kt` и `.kts` (ktlint через Spotless) |
| `./gradlew detekt` | только статический анализ; отчёт — `build/reports/detekt/detekt.html` |
| `./gradlew koverHtmlReport` | покрытие общих модулей тестами; отчёт — `build/reports/kover/html/index.html` |

- **Стиль** задаёт [`.editorconfig`](../../.editorconfig): стиль ktlint `intellij_idea`, то есть официальный стиль Kotlin.
  Android Studio форматирует так же (*Code → Reformat Code*), остальное исправит `spotlessApply`.
- **Правила Compose** проверяет compose-rules внутри того же `spotlessCheck`. Его замечания `spotlessApply`
  не исправляет — их правим руками.
- **detekt** работает на правилах по умолчанию; отличия — в [`config/detekt.yml`](../../config/detekt.yml).
  Замечание исправляем. Если правило мешает в конкретном месте, ставим `@Suppress` с именем правила
  и комментарием, почему.
- **Покрытие** пока без минимального порога. Порог введём, когда появится логика (Фаза 3).

### Swift (оболочка iOS)

- [Swift API Design Guidelines](https://www.swift.org/documentation/api-design-guidelines/), автоформат — SwiftFormat.
- Swift-кода минимум: точка входа и то, что Compose не умеет или делает хуже системы
  ([ADR 0009](../architecture/adr/0009-liquid-glass-native-navigation.md)).
- Главное — ясность в месте вызова. Фабрики начинаются с `make`, логические свойства читаются как утверждения
  (`isEmpty`). Аббревиатуры в Swift пишутся одним регистром (`url`, `URLSession`), не так, как в Kotlin.

### Тесты

- Имя класса: `<Класс>Test`. Имя теста — предложение в обратных кавычках:
  ``fun `groups identical photos from different sources`()``.
- Исключение — инструментальные тесты Android (`androidInstrumentedTest`): имена в обратных кавычках работают на
  Android только с API 30, а минимальная версия приложения — API 26. Там имена вида `groupsIdenticalPhotos_fromDifferentSources`.
- Общий код тестируем в `commonTest`; платформенный — в `androidUnitTest` / `iosTest` / `desktopTest`.

#### Скриншот-тесты

- Скриншот-тесты — Roborazzi на desktop (`desktopTest`, `runDesktopComposeUiTest` + `captureRoboImage`), по одному
  тестовому классу на компонент или раздел каталога. Рисуем в светлой и тёмной теме, на телефонной и desktop-шкале и
  при тексте 200% (`LocalDensity` с `fontScale = 2f`), потому что на desktop системного масштаба текста нет.
- Эталоны — PNG в `src/desktopTest/screenshots` модуля, в репозитории. Записывать их нужно на Linux: так же,
  как их сверяет CI, иначе сглаживание шрифтов даст расхождения.
- Обычный `check` ничего не снимает, только проверяет, что каталог рисуется. Сверка — `-Proborazzi.test.verify=true`
  (на CI отдельный шаг), запись — `-Proborazzi.test.record=true`.
- Изменили вид — запустите workflow [`screenshots.yml`](../../.github/workflows/screenshots.yml) на своей ветке
  (Actions → *Record screenshots* → *Run workflow*), скачайте артефакт `screenshots`, положите файлы в папку эталонов,
  посмотрите картинки глазами и закоммитьте. В PR покажите, что изменилось.

---

## 7. Документация

- Вся проектная документация — в [`docs/`](../README.md), на русском.
- `README.md` — на английском, [`README.ru.md`](../../README.ru.md) — его русская версия; меняем обе.
- Решения, которые сложно отменить (выбор библиотеки, протокола, формата данных), фиксируем в
  [ADR](../architecture/adr/README.md).
- Диаграммы — в Mermaid прямо в Markdown (GitHub их рендерит).
