# 2026-11-18 — Article identity and duplicate detection

**Status:** Partly superseded by [Article identity: guid first, link fallback, linkless entries stored](2026-11-23-article-identity-guid-first-link-fallback-linkless-entries-stored.md). The parts not covered there still apply.

**Decision:** Local identity is a `Long` autoincrement primary key. An
entry is a duplicate when the feed already holds the same `link` or the
same non-null `guid`, enforced by two unique indexes —
`(feedId, link)` and `(feedId, guid)` — with inserts using
`OnConflictStrategy.IGNORE`. SQLite treats `NULL` as distinct in unique
indexes, so articles without a guid coexist freely. Existing rows are
never overwritten on refresh, and entries without a link are not stored
because the MVP cannot open or share them.

**Alternatives considered:**

1. Synthetic `dedupeKey` column (`guid` else `link`) — one index and one
   rule, but it buries the article URL inside a derived string and adds
   a column that describes nothing the user sees.
2. `link`-only uniqueness — simplest, but an article re-published under
   a new URL (tracking parameters, `http`→`https`, edited slug) would be
   stored again, which is exactly what `guid` exists to prevent.
3. Repository-level "check then insert" — flexible matching, but the
   invariant would live in code rather than storage.
4. UUID string identities — portable identity with no benefit while
   there is no sync, at the cost of larger indexes.

**Rationale:** Two indexes over real columns keep the database as the
authority, so no write path can bypass duplicate detection.

**Consequences:** Two entries with different guids but the same link
merge into one row. Normalization is trim-only, so the same article
under a URL with changed query parameters is stored twice; recorded in
`LIMITATIONS.md`.
