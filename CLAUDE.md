# CLAUDE.md

Context for AI coding agents working in this repository.

## Project

**Pixroost** — a free, local-first app that unifies photos from the phone gallery and the user's clouds
(Yandex Disk, Dropbox, OneDrive, WebDAV, Google Photos picker/Takeout) into one feed, finds duplicates
across clouds, and sends originals to the user's own computer. Platforms: Android and Windows (+ Linux) for v1.0;
iOS and macOS come later (see docs/architecture/adr/0008-android-windows-first.md).
Stack: Kotlin Multiplatform + Compose Multiplatform.

Status: **early development** — phase 1 spikes are done (Android and Windows); phase 3 (core, database, feed)
is in progress; the local feed reads the Android gallery and selected desktop folders. Other sections are placeholders.
Design: mockups for the foundation, first run and feed in `docs/design/mockups/` are approved by the maintainer;
other screens are not drawn yet. Do not change the visual direction without the maintainer's approval.

## Where things are

- Product, architecture, conventions: `docs/` (Russian). Start with `docs/README.md`.
- Architecture decisions: `docs/architecture/adr/`.
- Planned module layout: `docs/tech/project-structure.md`.

## Rules

- Docs in `docs/` are written in **Russian**. Code, code comments, commit messages, branch names — **English**.
  `README.md` (EN) and `README.ru.md` (RU) must be kept in sync.
- Branches: `<type>/<issue>-<short-name>` (agent branches `claude/*` are allowed).
- Commits and PR titles: Conventional Commits, e.g. `feat(devices): add QR pairing screen`.
  Types and scopes: `docs/process/conventions.md`.
- Code follows `docs/process/conventions.md`, section 6, in spikes too: one top-level declaration per file
  (private previews stay with their component), helpers in files named by content, constants in a
  `<Area>Constants` object, packages by layer (`data/`, `domain/`, `ui/component/`, `ui/model/`), use cases end
  in `UseCase`, design system components are named by role without a project prefix.
- Squash merges into `main`; `main` must always build.
- Behavior or architecture change → update `docs/` in the same PR; hard-to-reverse decision → new ADR.
- Privacy: no analytics/ads SDKs, no network calls to third parties except the user's chosen cloud services.
- Anything that deletes user files must go through the cleanup safety policy
  (`docs/architecture/data-model.md`, "Правило безопасности удаления") and be covered by tests.
- Never commit secrets (keystores, `.p8`, `.env`, `local.properties`).
- Docs are public: write them for any contributor. No personal details, no "the owner knows X" or similar
  reasoning; justify decisions by the project's needs.

## Agent roles

Claude Code roles for this repository live in `.claude/agents/`: `developer`, `reviewer`, `architect-pragmatist`
and `architect-skeptic` (debate decisions that are hard to reverse), `designer`, `tester`, `researcher`.
For UI changes, the designer and lead use `docs/design/visual-review.md`. A visual sign-off requires
fresh running-app evidence for the affected platforms and a recheck of the reported state.
A lead session hands out issues to them and reports to the maintainer. Codex definitions live locally in
`.codex/agents/`; do not assume that Claude-specific tools or model names exist in Codex.
Local builds, tests and application checks are allowed. On Windows use `gradlew.bat`, JDK 25 and the
Android SDK from `local.properties`. When the `gradle-run` skill is available, use its compact-output wrapper
for agent-initiated Gradle commands. CI remains required before merging; iOS builds require macOS.
Read `.claude/notes/lead-state.md` at session start when it exists, and update it before context compaction.
The handoff records historical plans; it does not authorize starting old tasks or launching agents.
Everything the maintainer has to check by hand on devices is kept in the pinned issue #83 «Что проверить
мейнтейнеру»: the lead adds new checks there, ticks them off after the maintainer reports, and moves finished sections
into an archive comment of the issue so that the description lists only open checks.

## Building in a cloud session

- Project JDK is **25** (Gradle toolchain). UI rule: Compose everywhere; whatever Compose can't do well
  on iOS or macOS is built in SwiftUI (`docs/architecture/adr/0009-liquid-glass-native-navigation.md`).
- The environment's network access must allow `dl.google.com` (Google Maven and the Android SDK).
  Maven Central, the Gradle Plugin Portal and `services.gradle.org` are needed as well.
- Setup script for the environment (installs JDK 25 and the Android SDK; iOS builds need macOS and run in CI):

  ```bash
  #!/usr/bin/env bash
  set -eu
  apt-get update -qq
  apt-get install -y -qq openjdk-25-jdk-headless unzip
  SDK=/opt/android-sdk
  if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
    mkdir -p "$SDK/cmdline-tools"
    curl -fsSL -o /tmp/cmdline-tools.zip \
      https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
    unzip -q /tmp/cmdline-tools.zip -d "$SDK/cmdline-tools"
    mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
  fi
  yes | "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" --licenses > /dev/null || true
  "$SDK/cmdline-tools/latest/bin/sdkmanager" --sdk_root="$SDK" "platform-tools"
  echo "export ANDROID_HOME=$SDK" > /etc/profile.d/android-sdk.sh
  ```

  With licenses accepted, the Android Gradle plugin downloads the platform and build tools it needs.
