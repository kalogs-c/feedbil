# 2026-11-21 — Podcast step 3: audio URL storage and Media3 engine

**Status:** Active

**Decision:** Two changes make playback possible without a user-visible UI yet.

1. **Audio enclosure URL in storage.** Article rows gain a nullable `audioUrl`
   column (schema v5, hand-written `MIGRATION_4_5`, exported `5.json`). It is
   mapped from `RssItem.audio`, falling back to `rawEnclosure` only when its
   declared type starts with `audio/`, and every candidate passes through
   `HttpUrlValidator`; invalid or absent audio becomes `null`. Because existing
   rows are never overwritten on refresh, `ArticleRepository.store()` now also
   updates `audioUrl` (and chapters) for rows that already exist, using a
   null-safe `IS NOT` comparison so a no-op refresh does not re-emit the
   observed article list.
2. **Media3 1.11.1** (`media3-exoplayer`, `media3-session`) is the playback
   stack. It is the current stable Media3 line and already builds with Kotlin
   2.2, matching the pinned toolchain; 1.12.x is beta and was rejected.
   `kotlinx-coroutines-guava` is added at the existing coroutines version
   (1.11.0) solely to `await()` MediaController's `ListenableFuture`.
   ExoPlayer uses its own `DefaultHttpDataSource` with `FeedHttp.USER_AGENT`
   and the same 10 s/15 s timeouts; the OkHttp datasource module was rejected
   to avoid coupling to the OkHttp 5.x API.

A `PodcastPlaybackService : MediaSessionService` hosts one ExoPlayer and
publishes a media session with a pt-BR notification channel and a white play
small icon. The manifest now declares `FOREGROUND_SERVICE` and
`FOREGROUND_SERVICE_MEDIA_PLAYBACK` (the first permissions beyond `INTERNET`,
superseding the M8 statement) and a non-exported service with
`foregroundServiceType="mediaPlayback"`. A process-level `PlaybackController`
in `AppContainer` builds the `MediaController` lazily on first use so launching
the app does not start the service.

**Alternatives considered:** column-only without backfill (every existing
episode would stay unplayable); a separate audio table (no current consumer);
reusing the OkHttp datasource (extra module and version coupling); building the
controller eagerly at startup (service created on every launch); Media3 1.12
beta (unstable).

**Rationale:** The audio URL is feed-provided data that belongs on the article,
and the backfill is the same metadata-refresh rule already approved for
chapters. Media3 is the supported way to get background playback and standard
media controls; the chosen pins avoid the Kotlin-metadata and preview-version
problems documented for other dependencies.

**Consequences:** Audio streams are never stored or cached by the app; playback
requires a network connection. The service and permissions exist but no screen
can start playback until step 4, so there is nothing to verify on a device in
this milestone. Notification controls, audio focus, and lock-screen behavior
must be checked manually then; JVM tests cover storage, mapping, and the
migration only. `POST_NOTIFICATIONS` is not requested — media foreground-service
notifications are expected to be exempt, which still needs device confirmation.
