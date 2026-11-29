# 2026-11-28 — Skip launch refresh when background sync is enabled

**Status:** Active

**Decision:** The one-time automatic refresh on app launch runs only when
periodic background sync is disabled. Turning on "Sincronização em segundo
plano" makes a cold launch show the articles already stored; feeds are refreshed
by the scheduled worker instead. The manual trigger is now pull-to-refresh with
an overflow-menu fallback; the `FeedRefreshService.refreshAll()` logic used by
the worker is unchanged. The check is made in
`ArticleListViewModel.maybeAutoRefresh`, at the existing launch trigger, and
still marks the trigger as consumed so later list emissions cannot restart it.

**Alternatives considered:**

1. Keep the unconditional launch refresh — freshest on open, but it duplicates
   the background run's network work and can consume new articles first, leaving
   the opt-in sync notification with nothing to announce.
2. Remove the launch refresh unconditionally — simpler, but an app whose
   background sync is off would show no articles on first launch until the user
   discovers the manual action.
3. Keep refreshing on launch but suppress the background notification when the
   launch consumed new articles — avoids the empty notification but still
   downloads every feed twice.

**Rationale:** The user asked to stop syncing when the app is opened once
background sync is enabled. The existing settings seam
(`BackgroundSyncSettingsStore`) already provides the flag; gating only the
automatic trigger keeps the manual action and the worker independent of the
decision.

**Consequences:** With background sync on, a cold launch displays stored
articles only. The worker's first run is one full interval after the schedule
was enabled, so content may be up to one interval stale, and longer under Doze.
A failed scheduled run is no longer retried by the next launch. If the switch
is turned on while the app is open, a launch refresh that already ran is
unaffected.

**Supersedes:** the "Launch refresh and the manual action remain unchanged"
clause of
[2026-11-28-periodic-background-feed-sync](2026-11-28-periodic-background-feed-sync.md)
and the "once when the app process starts" rule in
[2026-11-19-refresh-triggers-launch-plus-manual-no-background](2026-11-19-refresh-triggers-launch-plus-manual-no-background.md),
for feed sync only. Manual refresh and the worker path are unchanged.
