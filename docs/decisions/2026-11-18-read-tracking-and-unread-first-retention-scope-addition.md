# 2026-11-18 — Read tracking and unread-first retention (scope addition)

**Status:** Active

**Decision:** Articles carry `lastReadAt: Long?` — `null` means the user
has never opened the article, any value is when they last did. When a
feed exceeds 100 articles, retention keeps unread articles in
preference to read ones, then the newest by `publishedAt`. The 7-day
expiry ignores read state.

**Alternatives considered:**

1. Boolean `isRead` — less information for the same column cost; the
   timestamp also answers "when" for future features.
2. No read tracking in the MVP (the original scope) — retention would be
   purely recency-based.

**Rationale:** Requested during Milestone 2 so that the cap does not
discard articles the user has not seen yet.

**Consequences:** Read state is an approved MVP addition; `ROADMAP.md`
§0 and §5 were updated. Opening an article must record `lastReadAt`
(Milestone 5) and the list should reflect read state (Milestone 4).
Retention ordering is intentionally not the same as list ordering.
