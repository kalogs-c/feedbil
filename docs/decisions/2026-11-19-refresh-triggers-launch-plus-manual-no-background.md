# 2026-11-19 — Refresh triggers: launch plus manual, no background

**Status:** Partly superseded by [Skip launch refresh when background sync is enabled](2026-11-28-skip-launch-refresh-when-background-sync-enabled.md) (the launch refresh is conditional on background sync being off) and by [Pull-to-refresh replaces the top-bar refresh button](2026-11-28-pull-to-refresh-replaces-top-bar-refresh.md) (manual refresh is now a gesture with an overflow-menu fallback, not a top-bar icon). The rest of this decision still applies.

**Decision:** All saved feeds are refreshed automatically once when the
article list first appears after the app process starts. Every later refresh
is an explicit top-bar action. There is no timer, no refresh on returning to a
still-running app, no pull-to-refresh, and no WorkManager job in M4.

**Alternatives considered:**

1. Manual only — simplest and predictable, but a fresh install with feeds
   added in M3 would show no articles until the user discovers the action.
2. Automatic on every resume when data is older than a time window — fresher,
   but needs a staleness policy and throttling, and causes network use every
   time the user returns to the app.
3. Periodic WorkManager refresh — runs while the app is closed, but Android
   makes intervals inexact and adds dependency/worker/retry complexity.
4. Launch once plus manual (chosen).

**Rationale:** The user asked for the smallest useful rule and explicitly
deferred background work. Keeping the refresh logic in a UI-independent
`FeedRefreshService` means a future worker can call the same method without
changing storage or refresh code.

**Consequences:** This supersedes the M3 "manual refresh only for the MVP"
decision. Returning to a backgrounded app whose process is still alive relies
on manual refresh; a failed launch refresh is not retried automatically.
An app opened with no feeds skips the automatic refresh entirely.
