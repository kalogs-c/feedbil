# Feedbil

[![Test](https://github.com/kalogs-c/feedbil/actions/workflows/test.yml/badge.svg)](https://github.com/kalogs-c/feedbil/actions/workflows/test.yml)
[![Release](https://github.com/kalogs-c/feedbil/actions/workflows/release.yml/badge.svg)](https://github.com/kalogs-c/feedbil/actions/workflows/release.yml)

Local-first Android RSS reader built with Kotlin and Jetpack Compose.
No account, no cloud sync, no app-owned backend: feeds and articles are
stored on the device, and AI summaries are generated on-device with
LiteRT.

## Downloads

Signed builds are published from version tags (`vMAJOR.MINOR.PATCH`). Each
tag becomes its own [GitHub Release](https://github.com/kalogs-c/feedbil/releases)
with an APK named after the version, and the newest one is reachable from the
[latest release](https://github.com/kalogs-c/feedbil/releases/latest) link.
Download the APK and install it directly on an Android 8.0+ device. Older
releases stay downloadable. These are automated, unreviewed builds, not a
Google Play release.

The MVP scope, milestones, and acceptance criteria are defined in
[ROADMAP.md](ROADMAP.md). Current work and open questions are tracked in
[STATE.md](STATE.md).

## Languages and conventions

- App UI language: Brazilian Portuguese (`pt-BR`). User-facing strings
  live in `app/src/main/res/values/strings.xml`; do not hard-code them in
  UI code.
- Source code, identifiers, comments, tests, and developer documentation:
  English.

## Requirements

- JDK: provisioned automatically by the Gradle wrapper via the
  `org.gradle.toolchains.foojay-resolver-convention` plugin (toolchain
  version 25, see `gradle/gradle-daemon-jvm.properties`).
- Android SDK installed on Windows (typically via Android Studio) with
  the API 37 platform and build-tools. Android Studio regenerates
  `local.properties` (not committed) with `sdk.dir` pointing at it.
- The project lives on the Windows filesystem (`C:\feedbil`). Build and
  run from Windows (`gradlew.bat` or Android Studio). Editing from WSL
  works, but Linux builds are not supported.

### JDK location on this machine

If `java` is not on `PATH` and `JAVA_HOME` is unset, point it at the
Android Studio JBR (OpenJDK 25) for the commands below:

```powershell
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
```

## Build and test

From Windows (PowerShell or cmd):

```powershell
.\gradlew.bat :app:assembleDebug      # build the debug APK
.\gradlew.bat :app:testDebugUnitTest  # run local unit tests
```

Instrumented tests (`.\gradlew.bat :app:connectedDebugAndroidTest`)
require a running emulator or a physical device with USB debugging
enabled.

On GitHub, the **Test** workflow runs the unit tests on every push and pull
request. The **Release** workflow runs when a `v*` version tag is pushed, and
builds and publishes the signed APK without re-running the tests. To release,
tag the commit and push the tag:

```powershell
git tag v1.0.0
git push origin v1.0.0
```

Keep the tag on that commit: `versionCode` comes from the tag, so moving a
tag to a new commit does not produce an app update.

## Project layout

Single-module app (`:app`), package `com.kalogsc.feedbil`:

- `app/src/main/java/com/kalogsc/feedbil/MainActivity.kt` — app entry
  point; hosts `ui/FeedbilNavHost.kt`, the four-destination navigation graph
- `app/src/main/java/com/kalogsc/feedbil/FeedbilApplication.kt`,
  `AppContainer.kt` — manual dependency container and startup retention
- `app/src/main/java/com/kalogsc/feedbil/ui/articles/` — combined article
  list, article detail screen, feed-HTML sanitizer, and their ViewModels;
  `ui/common/` holds pt-BR date formatting
- `app/src/main/java/com/kalogsc/feedbil/ui/feeds/` — feed list, add/edit
  form, and their ViewModels
- `app/src/main/java/com/kalogsc/feedbil/domain/` — feed and article
  models, retention rules, publication-date policy, feed date parsing, feed
  input validation
- `app/src/main/java/com/kalogsc/feedbil/data/local/` — Room entities,
  DAOs, and the versioned database
- `app/src/main/java/com/kalogsc/feedbil/data/` — repositories that hide
  storage details and the trigger-agnostic `FeedRefreshService`
- `app/src/main/java/com/kalogsc/feedbil/data/remote/` — shared HTTP
  client, feed fetcher, parser-to-article mapping, and typed fetch results
- `app/src/main/java/com/kalogsc/feedbil/ui/theme/` — OLED-friendly
  always-dark Material 3 theme

Database schemas are exported to `app/schemas/` and committed: every
schema change needs a migration, and there is no destructive fallback.

## Testing

`testDebugUnitTest` covers domain rules, storage and migrations, feed
fetching and mapping, refresh orchestration, validation, article HTML
sanitization, and all ViewModels.
Storage, parser, refresh, ViewModel, and Compose UI tests use Robolectric, so
they need no device; the first run downloads Robolectric's Android runtime
jars. Compose tests pin SDK 28 (Espresso's idle strategy needs an API level
Robolectric still provides). Compose tests assert accessible names, roles,
states, and key loading/empty/error content; they are not a substitute for
on-device TalkBack traversal. No test contacts a live feed: the parser runs
against fixtures in `app/src/test/resources/feeds/`.

## Documentation

- [STATE.md](STATE.md) — current milestone, next task and open questions
  (start here)
- [ROADMAP.md](ROADMAP.md) — MVP scope, decision gates, milestone plan and
  post-MVP backlog
- [AGENTS.md](AGENTS.md) — working agreement for AI-assisted development
- [DECISIONS.md](DECISIONS.md) — index of approved technical decisions; one
  file per decision under [`docs/decisions/`](docs/decisions)
- [docs/plans/](docs/plans) — approved plans not implemented yet
- [docs/changelog.md](docs/changelog.md) — completed post-MVP work
- [LIMITATIONS.md](LIMITATIONS.md) — known MVP limitations and device
  requirements
