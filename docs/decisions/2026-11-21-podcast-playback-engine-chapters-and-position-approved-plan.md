# 2026-11-21 — Podcast playback: engine, chapters, and position (approved plan)

**Status:** Partly superseded by [Background downloads](2026-11-24-background-downloads-podcast-episodes-and-ai-model.md): episodes can now be downloaded and played offline.

**Decision:** Add a simple podcast player for articles whose feed supplies an
`audio/*` enclosure. The approved shape is:

1. **Playback:** Media3 `ExoPlayer` hosted in a `MediaSessionService` foreground
   service. Playback continues with the screen off or the app backgrounded, and
   notification/lock-screen controls go through the media session. The manifest
   declares `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, the
   service uses `foregroundServiceType="mediaPlayback"`, and a notification
   channel is created. Media3 dependencies are added and their version pinned
   only after verifying it compiles with the current toolchain.
2. **UI scope:** Play/pause, progress, and a tappable chapter list live on the
   article detail screen; system controls come from the media session. A global
   in-app mini-player and a full-screen player are deferred.
3. **Chapter sources, in precedence order:** (a) inline `psc:chapters`
   (Podlove Simple Chapters) parsed from the raw feed XML; (b) timestamps such as
   `00:03:35` parsed from the already-stored description/content HTML; (c)
   Podcast Index `podcast:chapters` JSON, fetched only when the first two yield
   nothing. This order was chosen because (a) and (b) need no extra request,
   while (c) costs an extra GET and JSON parsing. Both psc and Podcast Index are
   widely accepted by podcast apps; psc is the older, more established inline
   format, while Podcast Index is newer and richer.
4. **Fetching:** `FeedFetcher` downloads the XML once and hands the string to
   rssparser's `parse(String)` (the API exists in the pinned 6.1.2), so the same
   bytes can also be scanned for psc chapters and the `podcast:chapters` URL
   without a second request. The optional JSON fetch uses the shared OkHttp
   client on the IO dispatcher.
5. **Storage:** schema v4 adds two tables — `chapters` (per article: start ms,
   title, source) and `playback_positions` (per article: position ms, updated at,
   cascade-deleted with the article). A position lives in its own table because
   `ArticleDao.observeAllWithFeed()` observes `articles`; writing a position
   column there would invalidate and recompose the whole list.
6. **Position writes:** the UI progress tick reads `player.currentPosition` in
   memory once per second without touching storage. The database is written only
   on pause, seek/chapter jump, playback end, app backgrounding, and a ~30 s
   throttle while playing as a guard against process death. No per-second writes.
7. **Audio:** stream from the enclosure URL. No download, no on-device cache, no
   offline audio — this keeps the existing "no complex offline media handling"
   out-of-scope rule.

**Alternatives considered (engine):** in-app-only Media3 (no foreground service
or new permissions, but unreliable with the screen off and no lock-screen
controls); plain `MediaPlayer` plus a hand-written notification (fewer
dependencies, but audio focus, buffering, and state handling must be
reimplemented). Foreground Media3 was chosen because long-form audio is the
core of a podcast and background play is expected.

**Alternatives considered (chapters):** description timestamps only (no real
psc support); always fetching and merging Podcast Index JSON with psc (more
complete but duplicate requests, since this feed publishes the same list in
both places); storing chapters as a JSON column on `articles` (fewer tables but
less honest and harder to test). Precedence-based extraction with a `chapters`
table was chosen.

**Alternatives considered (position):** a `lastPositionMs` column on `articles`
(simpler migration, but re-emits the observed article list on every write);
per-second writes (trivial to implement, but needless disk I/O). A separate
cascading table plus event-driven/coarse writes was chosen.

**Rationale:** Each choice is the smallest option that still delivers the
requested behavior: background play with system controls, all three chapter
formats seen in the example feed, and a saved position that does not churn the
UI. Feed-provided audio URLs and chapter titles are untrusted: only absolute
`http(s)` enclosure URLs are played, chapter titles are sanitized before
rendering, and chapter lists are size-capped.

**Consequences:** this supersedes the M8 "only INTERNET is declared" permission
statement — the two foreground-service permissions become the first additional
ones. The M4 cleartext-`http` decision still applies to feed and audio requests.
Media playback is a new dependency family; storage, parsing, and UI work are
split into separate milestones so each stays buildable and testable. Manual
verification of real streaming, notification controls, and position restore on
a physical device remains to be done by the user.
