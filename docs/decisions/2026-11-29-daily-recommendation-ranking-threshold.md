# 2026-11-29 — Daily-recommendation relevance threshold

**Status:** Active

**Decision:** `RecommendationRanker` skips a day when the best candidate scores
below **0.70**, replacing the plan's initial 0.20 estimate. Warm profiles use
semantic 0.50, recency 0.20, novelty 0.15 and quality 0.15; cold profiles use
recency 0.45, novelty 0.25 and quality 0.30 with no semantic term. Ties break
by newer publication time, then smaller article id.

**Alternatives considered:**

1. Keep 0.20 — rejected: the measured cosine floor is ~0.78 for both related
   and unrelated short pt-BR texts, so even weak candidates scored well above
   0.20 and `BELOW_THRESHOLD` was effectively unreachable.
2. Centre the cosine around a ~0.70 baseline and keep 0.20 — rejected for now:
   it changes the score's meaning and adds a calibration constant without a
   measured distribution of real recommendations.

**Rationale:** Raising the threshold preserves the simple weighted formula and
makes the explicit skip meaningful: fresh, on-topic articles pass while old,
short, low-novelty ones are skipped. Cold start still skips a weak candidate
(7-day-old, 120-character text scores about 0.55).

**Consequences:** The ranker remains pure and deterministic; the threshold is a
single public constant covered by unit tests. If real usage shows too many or
too few skips, recalibration should be a new decision backed by recorded
recommendation outcomes. No ranking feedback or save/feedback signals are
involved.
