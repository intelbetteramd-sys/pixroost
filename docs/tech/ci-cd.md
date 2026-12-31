# CI/CD

GitHub Actions. Для **публичных** репозиториев минуты стандартных раннеров, включая macOS, бесплатны.
Это одна из причин держать репозиторий открытым: сборка iOS в облаке ничего не стоит.

## Что уже есть

| Workflow | Что делает |
|---|---|
| [`ci.yml`](../../.github/workflows/ci.yml) | проверки и сборка на каждый PR и push в `main`, [подробно ниже](#ciyml--на-каждый-pr-и-push-в-main) |
| [`pr-title.yml`](../../.github/workflows/pr-title.yml) | проверяет, что заголовок PR соответствует [Conventional Commits](../process/conventions.md#2-коммиты) |
| [`labels.yml`](../../.github/workflows/labels.yml) | создаёт и обновляет лейблы из [`.github/labels.yml`](../../.github/labels.yml) |
| [`screenshots.yml`](../../.github/workflows/screenshots.yml) | вручную: записывает эталоны скриншот-тестов на Linux и кладёт их в артефакт `screenshots` ([как обновить](../process/conventions.md#скриншот-тесты)) |
| [`roadmap-setup.yml`](../../.github/workflows/roadmap-setup.yml) | вручную: привязывает эпики к вехам и лейблам |
| [`dependabot.yml`](../../.github/dependabot.yml) | раз в неделю обновляет GitHub Actions и зависимости Gradle: Kotlin с Compose и AndroidX — группами; AGP — только патч-версии, минорные поднимаем вручную, когда их поддерживает стабильная Android Studio |

## `ci.yml` — на каждый PR и push в `main`

| Job | Раннер | Что делает |
|---|---|---|
| `Build (ubuntu-latest)` | Linux | `./gradlew check` ([проверки кода](../process/conventions.md#проверки-кода), тесты на desktop и Android host, Android lint), debug APK, desktop-приложение; APK — артефакт сборки |
| `Build (windows-latest)` | Windows | то же на Windows: ловит проблемы путей и окончаний строк |
| `iOS` | macOS | тесты общего кода на симуляторе, фреймворк `PixroostKit`, сборка приложения из Xcode-проекта для симулятора без подписи |

- Обязательная сборка Ubuntu начинает с [проверки репозитория](../process/ai-development.md) и её тестов. Размер изменений и подсказки для ревью видны в шаге `Repository checks`.
- На Linux `SetupProbe` проходит мастер в изолированном профиле под Xvfb с тестовой папкой и архивом.
  Затем `NoTrayProbe` повторно открывает ленту из того же профиля. При отказе трея используется чистый профиль с приветствием.
  Проверяются два случая — системного трея нет или он не принимает значок. Во втором случае
  `reject_tray.py` занимает роль трея в отдельном сеансе Xvfb и не отвечает на запрос регистрации.
  Закрытие окна должно завершить процесс. Если он остался в фоне, проверка падает по тайм-ауту.
  В артефакт `desktop-no-tray` на семь дней попадают только кадры Compose мастера и ленты.
- На Linux после `check` отдельным шагом идёт сверка скриншотов: `desktopTest` с `-Proborazzi.test.verify=true`.
  Эталоны лежат в репозитории (`shared/designsystem/src/desktopTest/screenshots`), записаны на Linux; на Windows
  скриншоты не сверяются (шрифты и сглаживание отличаются). При расхождении картинки лежат в артефакте
  `reports-ubuntu-latest`, в `shared/designsystem/build/outputs/roborazzi`.
- Сравнение строгое (порог Roborazzi по умолчанию 1%): обновление Compose, Skiko, шрифтов или образа раннера может
  сдвинуть сглаживание. Тогда эталоны перезаписывают: *Actions → Record screenshots → Run workflow* на ветке обновления,
  скачать артефакт `screenshots`, положить в `src/desktopTest/screenshots`, посмотреть глазами и закоммитить
  ([как](../process/conventions.md#скриншот-тесты)).
- Actions закреплены по SHA коммита, версия — в комментарии; обновляет их Dependabot. Права — только чтение.
- Проверка заголовка PR использует `pull_request` и `pull-requests: read`; привилегированный
  `pull_request_target` для неё не требуется. Перед squash-слиянием проверяющий повторно сверяет заголовок с конвенциями.
- Кэш Gradle — `gradle/actions/setup-gradle` с открытым провайдером `basic`, кэш Kotlin/Native — `~/.konan`.
  Кэш Gradle пополняют только сборки `main`, PR его только читают.
- Новый push в PR отменяет предыдущий запуск этого PR.
- Если сборка упала, отчёты (тесты, detekt, lint) лежат в артефакте `reports-<раннер>`.
  Сбор рекурсивный (`**/build/reports/`), включая вложенные модули `shared/sources/*`.
- Тесты Room 3 уже входят в `check`: запросы DAO, каскады, WAL, наличие экспортированных схем и
  открытие БД, созданной из схемы v1, через `MigrationTestHelper`. Миграция 1 → 2 пересоздаёт составной индекс
  ленты и проверяется на сохранность данных. При появлении следующей версии схемы добавляются миграция и тест.
- Тесты `shared/library` также входят в `check`: группировка по датам в общем коде и проверки индекса/пагинации
  на реальной SQLite в `desktopTest`. Коннекторы проверяются отдельно; тесты индекса не заменяют системные разрешения.

### APK на телефон

После успешной сборки на Linux APK доступен в GitHub → **Actions** → **CI** → нужный запуск → *Artifacts*.
Войдите в GitHub и скачайте файл на телефон. APK хранится 14 дней без zip-архива (`archive: false`).

| Запуск CI | Отладочный ключ | Файл |
|---|---|---|
| Push в `main` с [настроенным секретом](#секреты-ci) `ANDROID_DEBUG_KEYSTORE` | Общий | `pixroost-debug-shared.apk` |
| Push в `main` без секрета или с пустым значением | Временный | `pixroost-debug-temporary.apk` |
| Любой PR или ручной запуск, включая запуск на `main` | Временный | `pixroost-debug-temporary.apk` |

Для обновления поверх установленной версии нужен тот же ключ. Сборка `shared` совместима с предыдущими
сборками CI и локальными сборками, подписанными тем же общим ключом. Для `temporary` каждый запуск создаёт
новый ключ, даже если имя файла совпадает. При смене ключа придётся удалить приложение перед установкой.
При этом локальные данные приложения будут потеряны. Релизная подпись в этом workflow не используется.

### Проверка и применение меток

[`labels.yml`](../../.github/workflows/labels.yml) запускается при изменении файла меток или самого workflow
в PR и при push в `main`, а также вручную. Задание `check` выполняет пробный запуск с правами
`contents: read` и `issues: read`. Для PR и ручных запусков вне ветки `main` на этом работа заканчивается.

После успешной проверки при push или ручном запуске на `main` задание `apply` получает `issues: write`
и создаёт или обновляет метки без удаления. Оба задания используют checkout по SHA и не сохраняют учётные данные.

### Что добавим

| Когда | Что добавить |
|---|---|
| Фаза 7 | `release-please.yml` и `release.yml` (ниже) |

## План

### `release-please.yml` — на push в `main`

[release-please](https://github.com/googleapis/release-please) читает коммиты Conventional Commits и держит
открытым PR «chore(release): 1.2.0» с обновлённым `CHANGELOG.md` и версией. Слияние этого PR создаёт тег
`vX.Y.Z` и GitHub Release.

### `release.yml` — на тег `v*`

| Job | Раннер | Результат |
|---|---|---|
| `android-release` | ubuntu | подписанный AAB → Google Play (внутреннее тестирование) и RuStore; APK → GitHub Release |
| `ios-release` | macos | архив → TestFlight через App Store Connect API — этап «iOS и macOS» |
| `macos-release` | macos | `.dmg`, подпись Developer ID, нотаризация, staple → GitHub Release — этап «iOS и macOS» |
| `windows-release` | windows | `.exe` (Inno Setup) → GitHub Release и сайт; MSIX → Microsoft Store |
| `linux-release` | ubuntu | `.deb` → GitHub Release (без официальной поддержки) |

Выпуск в production в сторах — **вручную** в консолях, после проверки бета-версии.

### `website.yml`

Сборка лендинга и деплой на GitHub Pages при изменениях в `website/`.

### Безопасность

- **CodeQL** (Java/Kotlin) — на PR и раз в неделю.
- **Dependabot** — Gradle и GitHub Actions, раз в неделю, группами.
- **Secret scanning** и **push protection** — включить в настройках репозитория.

## Секреты CI

Хранятся в *Settings → Secrets and variables → Actions*, никогда в репозитории.

| Секрет | Для чего |
|---|---|
| `ANDROID_DEBUG_KEYSTORE` | общий отладочный ключ Android (`debug.keystore` в base64) только для push в `main` |
| `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` | подпись Android-сборок (или Play App Signing + upload key) |
| `PLAY_SERVICE_ACCOUNT_JSON` | загрузка в Google Play |
| `RUSTORE_API_KEY` | загрузка в RuStore |
| `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_PRIVATE_KEY` | App Store Connect API (TestFlight) |
| `APPLE_DEVELOPER_ID_CERT_P12`, `APPLE_DEVELOPER_ID_CERT_PASSWORD` | подпись macOS |
| `APPLE_NOTARY_*` | нотаризация |
| `MS_STORE_*` | загрузка в Microsoft Store |
| секрет клиента Google для ПК (имя задаём при подключении) | подставляется в сборку desktop для входа в Google Photos Picker; Google такой секрет секретом не считает ([безопасность](../architecture/security-privacy.md)). В CI пока не подключён: появится вместе с входом в Google на шаге с облаками |

Секреты появляются по мере регистрации в сторах ([distribution.md](../release/distribution.md)).

Как добавить `ANDROID_DEBUG_KEYSTORE`: отладочный ключ Android Studio создаёт сама при первой сборке. В PowerShell
скопировать его в буфер обмена:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\.android\debug.keystore")) | Set-Clipboard
```

На Mac: `base64 -i ~/.android/debug.keystore | pbcopy`. Затем *Settings → Secrets and variables → Actions →
New repository secret*: имя `ANDROID_DEBUG_KEYSTORE`, значение — из буфера обмена.

## Защита `main` (настроить вручную)

Правила для `main` (только через PR, только squash, линейная история, обязательная проверка заголовка PR,
запрет force push) настраиваются через **Rulesets** — пошагово в
[настройке репозитория](../process/repository-setup.md#5-защита-ветки-main).
