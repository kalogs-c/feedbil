# 2026-11-29 — D4: daily-recommendation history in Room

**Status:** Active

**Decision:** Recommendation history lives in a Room `recommendations` table in
schema v10. The plan assumed v9, but v9 already holds the downloads migration,
so this feature adds `MIGRATION_9_10` instead. `articleId` is the primary key
with a foreign key to `articles` and
`ON DELETE CASCADE`; the row stores selection, delivery and open timestamps, a
generated explanation, and an applied score or skip reason for debugging. A
small `RecommendationRepository` records, queries and marks delivery/open;
`ArticleRepository` stays focused on feed data. Re-recording an existing article
is ignored, and delivery/open marks only fill empty timestamps, so a retry
cannot reset the first attempt's state.

**Alternatives considered:**

1. A history table without a foreign key so records survive article deletion —
   rejected: 7-day retention makes permanent history unnecessary, and orphan
   rows would need separate cleanup.
2. A single preference holding the last recommended article id — rejected: it
   cannot represent delivery/open state, skip reasons or the uniqueness needed
   to prevent repeats.

**Rationale:** A unique `articleId` makes duplicate recommendations safe, and
cascading deletion keeps history consistent with retention. The extra columns
are cheap and make skipped or failed runs explainable without a separate log.

**Consequences:** Deleting or pruning an article removes its recommendation row
and the daily run must not assume history outlives the article. The v9→v10
migration preserves existing feed/article data and ships an exported schema.
A day-level skip with no candidate article has no row here; the orchestrator's
typed result covers it. No scheduler, ranking or notification code depends on
this table yet.
