# 2026-11-30 — Retention count trim is date-only

**Status:** Active

**Decision:** When a feed exceeds `maxArticlesPerFeed`, `ArticleDao.trimToLimit`
keeps the newest articles by `publishedAt DESC, id DESC`, regardless of
`lastReadAt`. The 7-day age expiry still ignores read state.

**Alternatives considered:**

1. Keep unread-first count trimming (previous behavior) — protected unread
   articles, but when a trimmed read article was still served by the RSS feed it
   was reinserted on the next refresh as a fresh unread row, which could cycle
   through read articles and also discard attached state (playback position,
   summary, chapters, embeddings, recommendation history).
2. Preserve read/attached state across resurrection (read-identity tombstone or
   equivalent) — addresses the root cause, but needs a schema/design change;
   planned as follow-up work.

**Rationale:** The unread-first rule caused a visible refresh bug: read
articles disappeared, then came back unread after a subsequent refresh, and
podcast progress could reset. Date-only trimming removes that specific
unread-first cycle immediately while keeping retention deterministic.

**Consequences:** Read articles are no longer protected from count trimming. A
deleted article that is still served by the RSS feed can still be reinserted as
a new row, so read/progress/attached-state loss remains possible until the
resurrection fix is implemented. This supersedes the count-trim ordering part
of `2026-11-18-read-tracking-and-unread-first-retention-scope-addition.md`.
