# 2026-11-19 — Store initial articles on add and URL change

**Status:** Active

**Decision:** The feed-validation fetch is reused: after a new feed is saved,
or after an existing feed's URL changes, its parsed items are mapped and stored
immediately with that feed's id. Renaming only never fetches. If article
storage fails, the feed remains saved and the next refresh heals the gap.

**Alternatives considered:** Require a manual refresh after adding (wastes the
fetch and shows an empty list), wrap feed and articles in one transaction
(across two repositories, which complicates the established boundaries), and
delete old articles when a URL changes (silent data loss).

**Rationale:** A new subscription should show content immediately without a
second request; retention will remove stale articles from a replaced URL
without deleting user history by hand.

**Consequences:** A feed can exist with `lastFetchedAt = null` if the initial
store failed; that is intentional and self-healing.
