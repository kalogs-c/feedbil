# 2026-11-29 — Daily recommendations: best-effort refresh before ranking

**Status:** Active

**Decision:** The 08:30 daily run always performs a best-effort
`FeedRefreshService.refreshAll()` before building the interest profile, even
when periodic background sync is enabled. The refresh has a bounded time
budget; failure, offline state or partial feed failures fall back to stored
articles. The daily run itself never posts a feed-sync notification.

**Alternatives considered:**

1. Use only stored articles — rejected: recommendations could rely on stale
   data when background sync is off.
2. Refresh only when background sync is off — rejected by the user: an extra
   network pass is accepted in exchange for fresh candidates every day.

**Rationale:** `FeedRefreshService.refreshAll()` does not post notifications;
only `FeedSyncWorker` does, so the daily refresh does not post a second sync
notification. If it consumes new articles first, a later periodic worker may
see none and post nothing — an accepted side effect. It can duplicate network
work with the periodic worker, which is also accepted.

**Consequences:** The orchestrator must bound the refresh, ignore its failures
except for a typed skip/failure record, and allow ranking to proceed from
whatever articles survived retention. The 08:30 worker must not set a
required-network constraint, otherwise the offline fallback is unreachable.
Device testing should cover an offline 08:30 run and a run that overlaps
periodic sync.
