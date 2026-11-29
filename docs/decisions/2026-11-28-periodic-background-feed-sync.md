# 2026-11-28 — Periodic background feed sync

**Status:** Partly superseded by [Skip launch refresh when background sync is enabled](2026-11-28-skip-launch-refresh-when-background-sync-enabled.md): the launch refresh no longer runs while this feature is on. The schedule, worker and notification rules still apply.

**Decision:** Feed sync can run periodically in the background, opt-in from a
new "Sincronização em segundo plano" settings page. The page follows the
two-step settings pattern: a top-app-bar switch (off by default), a fixed set
of intervals (15 min, 30 min, 1 h, 3 h, 6 h, 12 h, 1 d, 3 d, 7 d), and an
option to notify after each sync. When the switch is off, both options are
disabled.

Scheduling uses the existing WorkManager dependency with a unique periodic
request, a `CONNECTED` network constraint, and an initial delay of one full
interval, so the first scheduled run happens a full interval after enabling.
Changing
the interval uses `ExistingPeriodicWorkPolicy.REPLACE`; turning the feature off
cancels the request. Timing is best-effort: WorkManager intervals are inexact
and Doze can delay them.

The worker calls the existing `FeedRefreshService.refreshAll()` on the same
application-scoped instance as the manual and launch triggers, so the process
mutex serialises them and duplicate detection and retention are unchanged. The
notification announces the number of newly stored articles that **survived
retention** (not the pre-prune insert count), skips zero and failure cases, and
lists up to three feed-level tag names from `TagRepository.getByFeed`, in pt-BR.
It uses its own `IMPORTANCE_DEFAULT` channel and its own one-shot notification
rationale; a permission denial leaves sync running silently and keeps the
notify option off. Tag names are stripped of control characters and bounded
before display because they are untrusted feed-derived text.

Settings live in the existing `feedbil_settings` SharedPreferences file behind
`BackgroundSyncSettingsStore`. `notify` is read by the worker at run time, so
toggling it does not disturb a queued schedule.

**Alternatives considered:**

1. No background sync (the current M4 rule) — predictable and battery-friendly,
   but feeds are only fresh when the app is opened.
2. `AlarmManager` exact alarms — precise timing, but extra permission and
   battery-policy complexity that WorkManager already avoids.
3. Self-rescheduling one-time worker — needed only for sub-15-minute intervals,
   which WorkManager periodic work does not allow; the preset floor of 15
   minutes avoids it.
4. Reusing the downloads notification channel and rationale — less code, but
   silent, mislabelled notifications and a single global rationale that the
   first download would consume.

**Rationale:** The user asked for a configurable background sync with an
opt-in notification. WorkManager, the rationale dialog and the refresh service
already exist; this decision only adds a periodic schedule and a separate
notification path. Counting surviving articles keeps the notification honest
when retention trims a large batch.

**Supersedes:** the "no timer, no refresh on returning to a still-running app,
no WorkManager job" part of
[2026-11-19-refresh-triggers-launch-plus-manual-no-background](2026-11-19-refresh-triggers-launch-plus-manual-no-background.md),
for feed sync only. A later decision made launch refresh conditional on this
feature being off; the manual action remains unchanged. It
also resolves the "Background work" decision gate in `ROADMAP.md` §2 and the
"Sync feeds in the background at a configurable interval" proposal in §9.

**Consequences:** Background network use is now opt-in and user-controlled;
device verification of Doze behaviour, notification sound/tap, permission
denial, reboot and TalkBack remains with the user. WorkManager's library
manifest already supplies `RECEIVE_BOOT_COMPLETED`; force-stopping the app still
disables scheduled work. A manual refresh that consumes new articles first
leaves the background run with zero new articles, so no notification is posted.
`REPLACE` cancels a refresh already in flight when the interval changes, and
keeping periodic work pending keeps WorkManager's boot receiver active; the
interaction with the media-playback foreground service after a reboot needs a
device check.
