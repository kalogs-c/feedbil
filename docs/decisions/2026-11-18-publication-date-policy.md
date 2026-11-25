# 2026-11-18 — Publication date policy

**Status:** Active

**Decision:** `articles.publishedAt` is always present. It holds the
feed-provided date when one parses, and otherwise the time the entry was
stored. Future dates are accepted as given. The 7-day rule deletes rows
strictly older than the cutoff; a row exactly 7 days old is retained.

**Alternatives considered:**

1. Nullable `publishedAt` with a separate observation timestamp used
   only for ordering and retention — the most honest model, but it was
   rejected in favor of always having a date to display.
2. Treat dates more than 24h in the future as missing — protects against
   misconfigured feeds at the cost of another special case.
3. Drop entries without a usable date — loses many real articles.

**Rationale:** Ordering and retention need a value for every article;
undated feeds are common. Freezing the fallback at insert time (instead
of evaluating "now" when querying) keeps undated articles from looking
permanently fresh.

**Consequences:** This is a deliberate exception to "never invent feed
data": the list may show the observation time as an article's date, and
the stored value cannot be distinguished from a real one later. Noted in
`LIMITATIONS.md`.
