# 2026-11-21 — Podcast step 4: player UI choices

**Status:** Active

Approved by the user before implementing the article-screen player:

1. **Bottom mini-player bar** on the article detail screen: the current chapter
   title above a progress bar, play/pause on the right, and a "Capítulos" action
   opening a sheet of clickable chapter rows. No full-screen player or global
   mini-player yet.
2. **Inline timestamps are clickable** in the rendered feed content, but only
   for articles with `audioUrl != null`. The pure `ArticleContentFormatter`
   takes a `timestampsClickable` flag supplied by the screen; it never decides
   what a podcast is. Text articles keep their timestamps as plain text.
3. **Resume affordance:** a "Continuar de onde parou" button appears when a
   saved offset exists; tapping it (or the main play button) starts from that
   offset. Playback never starts automatically on open.
4. **Shared player state:** `PlaybackController` publishes one
   `StateFlow<PlaybackSnapshot>` from a single `Player.Listener` plus a 1-second
   in-memory ticker. The ViewModel depends on a small `PodcastPlayer` interface
   so it can be tested with a fake. Position is written on pause, seek, end,
   `ON_STOP`, and a 30-second throttle — never every second.

**Alternatives considered:** a card above the article content and a full-screen
player (both heavier than the requested bar); chapter rows only without inline
timestamp clicks (the user explicitly asked for both); auto-resume on open
(rejected as surprising); a listener attached per screen (duplicated state and
tickers).

**Rationale:** The bar keeps controls reachable without covering the article;
gating timestamp links on the audio URL prevents non-podcast text from showing
false chapter affordances; the shared state and interface keep future screens
and tests simple.

**Consequences:** The player UI adds no new permissions or dependencies.
Notification controls, streaming, audio focus, resume, and TalkBack still need
a device check by the user; JVM tests cover state mapping, actions, and
accessible names only.
