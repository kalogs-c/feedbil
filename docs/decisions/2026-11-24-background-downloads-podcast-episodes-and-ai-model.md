# 2026-11-24 — Background downloads (podcast episodes and AI model)

**Status:** Active

**Decision:** Downloads run in a WorkManager one-time worker that promotes
itself to a data-sync foreground service, using one OkHttp streaming
downloader with `.part` files, HTTP Range resume and a URL sidecar so a stale
partial from another source is never appended. A `downloads` Room table
(schema v9) is the single source of truth for transfer state; episode rows
cascade with their article and their files are removed by retention cleanup.
Both the model and episodes use this subsystem. Downloads continue when the
app is backgrounded, the screen closes or the process dies, and a completion
notification is posted on a separate id from the foreground progress
notification.

`POST_NOTIFICATIONS` is requested contextually on the first download after a
one-time rationale popup explaining that notifications show progress and the
finished state. If permission is denied, the download still runs and a short
note explains that notifications are unavailable. The AI model popup gains
"Continue lendo": dismissing it (by button, back or outside tap) keeps the
transfer running; "Cancelar download" cancels the work and removes the file.
Episode downloads are started from the mini-player; a completed download is
played from its local file, falling back to the feed URL when absent.
Tapping the episode notification opens that article via an activity extra.

**Alternatives considered:**

1. WorkManager + data-sync FGS (chosen) — survives process death, one shared
   engine for media and the model, and the same dependency the daily
   recommendation plan will need. Cost: a new pinned dependency, two new
   permissions and notification permission handling.
2. Media3 `DownloadService` — media-specific and brings its own cache/database;
   it cannot serve the model file without a second subsystem.
3. System `DownloadManager` — least code, but limited progress/branding and
   the model would need relocating and size validation outside `filesDir`.

**Supersedes:** the 2026-11-21 podcast decision's "no download, no on-device
cache, no offline audio" point and the M6 "foreground-only model download"
choice (also listed as deferred in `LIMITATIONS.md`). The model file name and
expected byte count are unchanged; `ModelManager` now only owns file identity
and state mapping, while the transfer lives in the download subsystem.

**Rationale:** The user asked for user-selected episode downloads and the same
background behavior for the ~2.59 GB model. A single resumable engine avoids
duplicating cancellation, notifications and progress UI. The rationale popup
and "Continue lendo" follow the user's explicit request to keep downloading
after leaving the popup rather than treating dismissal as cancellation.

**Consequences:** Room schema v9 takes the version slot the daily
recommendation plan had reserved; that plan's tables shift to v10/v11 when
implemented. WorkManager's library manifest also brings `ACCESS_NETWORK_STATE`,
`WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED`; the app still does not read
connectivity state in its own code. Data-sync foreground services have a time
cap on recent Android versions and Doze can delay work; a very slow model
transfer can be interrupted and resumes on the next launch. There is no
download size quota in this pass. Verified 2026-11-24: all 575 JVM tests pass
(0 failures) and both debug and release APKs assemble. Manual device checks of
background execution, notifications, offline playback and TalkBack remain.
