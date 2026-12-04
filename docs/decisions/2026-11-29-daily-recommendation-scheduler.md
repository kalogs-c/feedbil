# 2026-11-29 — Daily recommendations: isolated 08:30 work chain

**Status:** Partly superseded by D14 (2026-12-04). The isolation from feed sync,
the absolute target and the no-network-constraint parts remain; the single
08:30 chain, one-per-local-day contract and zone-change exception are replaced
by independent per-slot work.

**Decision:** Schedule the daily recommendation with a uniquely named, one-time
WorkManager work item that reschedules itself for the next local 08:30. It is
isolated from the periodic feed-sync worker: separate work name, separate
notification channel and notification id, and no shared trigger. The work has
no required-network constraint, so an offline 08:30 run can still rank stored
articles (D5). Scheduling on app start is idempotent (`KEEP` an existing chain).
Skips and failures also enqueue the next run and never retry immediately. At
most one recommendation is delivered per local calendar day. The target is an
absolute instant computed with the zone's DST rules, so a DST offset change
does not move it; a zone-id change re-targets on the next app start, except
while the pending run is already due or running, which must not be cancelled.

**Alternatives considered:**

1. A 24-hour periodic worker — rejected: it drifts away from 08:30 and needs
   extra guards to avoid duplicate daily runs.
2. `AlarmManager` exact alarms — rejected: adds permission and battery-policy
   complexity while WorkManager is already used for background work.

**Rationale:** A self-rescheduling one-time request hits the intended local
time and survives process restarts without a second scheduling framework.
Isolation prevents the daily notification from colliding with the existing
feed-sync notification.

**Consequences:** 08:30 is best-effort under Doze, reboot and force-stop; a
delayed run is delivered only if the article is still valid and the local day
has not already produced a recommendation. The worker must not post on
`Skipped` or `Failed` results and must reschedule exactly once in every path.
