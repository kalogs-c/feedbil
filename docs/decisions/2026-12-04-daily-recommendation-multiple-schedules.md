# 2026-12-04 — D14: multiple daily recommendation schedules

**Status:** Active

**Decision:** The daily recommendation supports a list of user-selected local
times, up to ten, each repeating every day. Every configured time produces its
own recommendation and its own notification. This replaces the single 08:30
chain and the "at most one recommendation per local day" contract from D9.

- Progress is **one recommendation per schedule occurrence per local day**.
  Slots are independent: a delayed or retrying slot never blocks another.
- Each schedule occurrence is a uniquely named one-time WorkManager request
  (`feedbil_daily_<slotMinutes>_<attemptEpoch>`, policy `KEEP`, common tag).
  There is no shared chain and no `APPEND` branch.
- Retries are independent per slot: every 30 minutes, aligned to the slot grid,
  never later than 2h30 after the slot, and never inside the 30 minutes before
  the next configured slot. The first attempt is still allowed inside the 2h30
  window. A removed or changed time self-retires when its work next runs.
- Slot progress is derived from the existing `recommendations` rows inside
  `[slotTarget, nextSlot)`. The next boundary is chosen by instant, so a
  spring-forward gap that reorders two local times cannot overlap their
  windows. There is no day-state preference store. A pending row whose article
  was read or deleted is deleted so it cannot block a later ranking, and a row
  older than 2h30 is retired at startup and before each slot run. The Room
  schema is unchanged.
- The notification greeting follows the **actual delivery hour**, not the
  configured time: 03:00–12:59 "Bom dia Feedbil", 13:00–18:59 "Boa tarde
  Feedbil", 19:00–02:59 "Boa noite Feedbil".
- The old one-chain, fixed 08:30, fixed 11:00 cut-off and D9 zone-change
  exceptions are replaced by the rules above.
- At least 30 minutes must separate two schedules (circular across midnight).
  This keeps each slot's row window unambiguous. A spring-forward collision of
  two local times delivers that instant once and starts the later slot's chain
  from the following day.

**Alternatives considered:**

1. Keep one shared chain and enqueue each slot with `APPEND` — rejected: a late
   slot serializes or swallows the next one, and a re-executed worker can branch
   the chain.
2. Store per-slot day state in `SharedPreferences` — rejected: non-atomic across
   midnight, clobbers state, and duplicates information already in the
   recommendation rows.
3. Add an owning-slot column to `recommendations` — rejected for this scope: a
   schema migration is not needed once schedules are at least 30 minutes apart
   and the window end is the next slot.
4. Reconstruct the target date from the delay at run time — rejected: a retry
   after midnight would lose the original occurrence and greeting.
5. A fixed 11:00 cut-off — rejected: it closes every afternoon and evening slot.

**Rationale:** Independent per-occurrence work is the only shape in which each
configured time can be late or retry without affecting the others. Deriving
progress from existing rows removes a second source of truth and keeps the
database at v11. Resolving the greeting at delivery keeps the message honest
when WorkManager runs late.

**Consequences:** A late-night slot can deliver after midnight with an evening
greeting. Multiple notifications can remain in the shade; grouping is out of
scope. Each slot performs the existing best-effort refresh, so several slots
increase network and inference cost. The user may edit schedules while the
feature is off; enabling syncs the next occurrence of every saved time. D9 is
partly superseded (scheduling shape and day contract); D11 is partly superseded
(retry window and pending recovery; the 11:00 cut-off is removed).
