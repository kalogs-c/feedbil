# 2026-11-29 — D12: podcast progress from stored positions

**Status:** Active

**Decision:** The daily interest profile reconstructs podcast progress from
`playback_positions` as one interaction per article: the latest saved position
at or above the existing one-minute threshold, with neutral strength 1.0. The
10% fraction rule of the `podcastProgress` factory cannot be reapplied because
durations are not persisted, so it is not used for stored history.

**Alternatives considered:**

1. Persist episode duration in Room and use the exact fraction — rejected for
   now: a schema v12 migration plus player wiring is out of scope for Step 8.
2. Omit podcast progress — rejected: D8 approved it as an existing signal.
3. Treat any non-zero position as progress — rejected: a few seconds is not
   meaningful listening.

**Rationale:** A saved offset past one minute is a real, already-recorded
signal. Keeping the projection pure avoids new instrumentation and preserves
D8's extensible interaction model.

**Consequences:** `Interaction.strength` is a heard fraction only when a
duration is known; the stored-position helper documents the neutral value.
Two opens of the same article still count as two events, but podcast progress
is emitted at most once per article so repeated writes cannot inflate weight.
