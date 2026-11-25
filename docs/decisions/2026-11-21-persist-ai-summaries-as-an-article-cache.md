# 2026-11-21 — Persist AI summaries as an article cache

**Status:** Partly superseded: [Sparkles icon is the only summary action](2026-11-21-sparkles-icon-is-the-only-summary-action.md) removed regeneration and starts stored text hidden; [Separate share prompt, streaming preview, and confirmation](2026-11-21-separate-share-prompt-streaming-preview-and-confirmation.md) stopped AI sharing from reusing the cached summary.

**Decision:** A generated summary is stored in a nullable `summary` column on
the `articles` table (schema v3, hand-written `MIGRATION_2_3`). Opening an
article reads that column first: a cached summary is shown immediately and no
inference runs. With no cached summary and a ready model, the screen offers
generation, which writes the text to the database and shows it. With no model
installed, the screen offers the download action; a cached summary, if any,
stays visible above it. The existing regenerate button reruns inference and
overwrites the cached value; a failed regeneration leaves the cached text and
the stored value unchanged. The cached text also stays visible while a
regeneration runs. The write uses `NonCancellable` so leaving the screen cannot
drop it, and a write failure never turns a successful summary into an error
state.

This supersedes the 2026-11-19 M7 choice to keep summaries only in ViewModel
memory and its rejection of "persist summaries in the articles table"; the
user explicitly asked for reuse across screen exits and restarts.

**Alternatives considered:**

1. Nullable `summary` column on `articles` (chosen) — one `ALTER TABLE`, no new
   entity or DAO, and article deletion/retention removes the cached text with
   its row. Article content is immutable in storage, so the cache cannot go
   stale relative to the text it summarizes.
2. A separate `article_summaries` table keyed by article id with cascade
   delete — cleaner separation of generated data from feed data and room for
   `generatedAt`/model id, but a new entity, DAO, migration, and test surface
   with no current consumer for that metadata.
3. Keep in-memory-only reuse — no schema change, but does not meet the request.

**Rationale:** The user asked for a cache that survives leaving and reopening
the article. Option 1 is the smallest change that delivers it, reuses the
existing migration discipline, and keeps all storage access behind
`ArticleRepository`. The domain `Article` stays a feed-supplied model; the
summary is read and written through dedicated repository methods.

**Consequences:** AI sharing can reuse a cached summary even when the model is
missing, because the summary state is populated on load before the model check.
Cached text is not versioned, so a future model change would not invalidate
old summaries automatically. Regeneration is the only way to replace a
summary. The exported schema `3.json` is committed and the v2→v3 migration is
covered by a test that writes through the migrated column.
