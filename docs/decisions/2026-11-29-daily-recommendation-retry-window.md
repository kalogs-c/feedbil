# 2026-11-29 — D11: daily retry window and pending recovery

**Status:** Partly superseded by D14 (2026-12-04). Retry timeouts and pending
recovery remain per occurrence; the fixed 11:00 cut-off, the day state and the
one-recommendation-per-local-day rule are replaced by the per-slot window and
grid retries.

**Decision:** The daily run is idempotent per local calendar day. A successful
selection marks the day `DONE` and is never ranked again. A skipped or failed
attempt before 11:00 local time marks the day `RETRYABLE`, so a later trigger
the same day can try again. At or after 11:00 the day is `CLOSED`, and even a
first attempt that late is skipped. A pending selection recovered from storage
is returned before the day-state checks, including after 11:00, so a process
death between persisting the selection and posting the notification cannot
strand it.

**Alternatives considered:**

1. Close the day on any terminal outcome — rejected by the user: a transient
   failure should get one more chance that morning.
2. Retry after every failure with no time limit — rejected: a "Bom dia
   Feedbil" notification later in the day is off-message.
3. A fixed number of retries — rejected: there is no second trigger before
   Step 10, so a count would be arbitrary.

**Rationale:** One recommendation per morning is the product contract; a short
retry window makes transient failures recoverable without extending the
delivery window indefinitely.

**Consequences:** Step 10 must supply a later trigger before 11:00 for retries
to actually happen; Step 8 itself has no scheduler. Pending rows from a
previous local day are not delivered late, and their articles remain excluded
by the unique-article history (D4). The cut-off uses the device timezone and
the same clock reading as the rest of the run.
