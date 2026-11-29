# 2026-11-29 — D8: interaction signals for the interest profile

**Status:** Active

**Decision:** The interest profile uses only signals the app already stores:
article opens (`articles.lastReadAt`), opens from a recommendation
(`recommendations.openedAt`) and meaningful podcast progress
(`playback_positions`). Opens are weak signals; a recommendation open is a
stronger version of the same act. Signals are modelled as an extensible type
carrying article, feed, timestamp, signal type and weight, so later signals can
be added without changing the profile builder's shape.

**Alternatives considered:**

1. Add dwell-time or reading-completion tracking — rejected: "reading" cannot
   currently be distinguished from "opening", and new instrumentation is a
   separate feature.
2. Add saves and explicit thumbs up/down first — rejected: bookmarking and
   feedback are explicitly out of scope for daily recommendations.

**Rationale:** The available signals are enough to personalize ranking without
inventing user intent. An extensible signal type keeps D8's alternatives cheap
later, without building their tracking or UI now.

**Consequences:** No new storage, permissions or UI are required for signals.
The pure domain layer must handle missing article vectors and expose an
`InsufficientHistory` result for cold start. Recommendation-open signals will
be absent until notification tap recording lands in Step 9; the domain type is
ready for them. Repeated opens count as separate events, but Step 8 should emit
at most one podcast-progress interaction per article (latest position wins) so
polling cannot sum fractions. The first usable vector fixes the dimension and
later mismatches are skipped, so Step 5 must invalidate cached vectors when the
embedding model or its dimension changes. Weights and time decay are verified
with deterministic unit tests, not device data.
