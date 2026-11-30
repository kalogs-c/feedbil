# 2026-11-19 — Combined article query and ordering

**Status:** Active

**Decision:** A Room join exposes `ArticleListItem(article, feedName)` as a
`Flow`, ordered by `publishedAt DESC, id DESC`. Read state is shown with an
unread dot and a bolder title; there is no read filter or mark-as-read action
in M4.

**Alternatives considered:** Per-feed queries only (the articles-first home
needs a combined list), a view with a copied feed name (would go stale on
rename), and read/unread filtering (not in the MVP scope).

**Rationale:** Room invalidates the joined query when articles or feeds
change, so refresh, renames, deletes, and later read-state updates all appear
without manual reloads. Retention ordering is intentionally different: the
count trim keeps the newest articles by `publishedAt DESC, id DESC` regardless
of read state, while the list orders purely by date.

**Consequences:** Read state cannot be changed from the M4 screen; M5 will
record it when an article is opened and the indicator will update through this
same Flow.
