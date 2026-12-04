# 2026-11-30 — D13: stale pending recommendation cleanup

**Status:** Partly superseded by D14 (2026-12-04). The delete-unread/undelivered
rule and delivery ordering remain; the "before the start of the local day"
cut-off is replaced by a rolling `now - 2h30` cut-off.

**Decision:** At app startup, after retention pruning, delete `recommendations`
rows that have a non-blank explanation but neither `deliveredAt` nor `openedAt`
and whose `selectedAt` predates the start of the current local day. Delivery
marks the row before calling the notification platform and clears the mark if
the post is refused, so a posted row can never look undelivered to this cleanup.
Delivered and opened rows are never deleted. Embedding rows need no separate cleanup:
they cascade when an article is pruned and are invalidated by model or dimension
at the start of each daily run.

**Alternatives considered:**

1. Keep stale pending rows forever — rejected: a delivery that never happened
   would exclude its article from all future recommendations (D4).
2. Mark stale rows as expired instead of deleting them — rejected: the table
   has no user-visible history of undelivered selections, so a marker would add
   state without benefit.
3. Clean up during the daily run — rejected: startup already owns retention
   cleanup, and the run has no delete seam.

**Rationale:** A selection from a past local day can never be delivered (D11).
Removing it frees its article for a later day without allowing a second
notification for an article the user already received.

**Consequences:** Cleanup uses the device timezone at startup, so an app left
running across midnight keeps a stale row until the next launch. If the process
dies after marking delivery but before posting, the day's notification is lost
rather than risking a second one for the same article later. Skip reasons remain
typed results and log lines rather than stored rows; the `skipReason` column
stays unused.
