# 2026-11-21 — Player enhancements after device testing

**Status:** Active

Approved after the user tested step 4 on a device:

1. **No "Continuar de onde parou" chip.** A saved offset is applied silently by
   `load()` when the article opens; the play button resumes it. When an episode
   reaches `STATE_ENDED`, its stored position is written as `0` so the next open
   starts from the beginning.
2. **Prepare on open.** As soon as a podcast article loads, the ViewModel calls
   `PodcastPlayer.load(...)` — `setMediaItem(item, savedOffset)` + `prepare()`
   without `play()`. `PlaybackSnapshot.isLoading` covers the interval until
   `STATE_READY`, during which the mini-player shows a labelled spinner instead
   of the play button; duration and position then come from the real player.
   The user accepted that this replaces the shared player's item and therefore
   stops a different episode that was playing. A separate probe player was
   considered and rejected for now as unnecessary complexity. The idle
   notification is hidden via `SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER` so
   preparing alone produces no notification.
3. **Scrubbable progress.** A Material3 `Slider` replaces the read-only bar.
   The dragged value is local preview state; a single `seekTo` is issued in
   `onValueChangeFinished`, avoiding a seek storm and fighting the 1-second
   ticker. It is disabled until the real duration is known.

**Alternatives considered:** a second short-lived probe player to read metadata
without interrupting playback (more complex); `MediaMetadataRetriever` on the
URL (less reliable for remote MP3 duration); seeking continuously during the
drag (many range requests); keeping the resume chip (rejected by the user).

**Rationale:** These are small, user-requested refinements to an already working
player; the simple single-player preparation keeps the design honest about
there being one audio output.

**Consequences:** Opening a podcast article now performs a partial network read
even if playback never starts (still stream-only, no cache). Switching articles
stops the previous episode. Both need confirmation on a device; the JVM tests
cover load/resume/end/scrub state mapping and Compose semantics only.
