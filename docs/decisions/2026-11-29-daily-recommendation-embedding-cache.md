# 2026-11-29 — D7: article embedding cache in Room

**Status:** Active

**Decision:** Article vectors are cached in an `article_embeddings` Room table
(schema v11, `MIGRATION_10_11`) with `articleId` as primary key and a foreign
key to `articles` with `ON DELETE CASCADE`. Each row records the model id,
output dimension, the vector as a BLOB and a creation timestamp. A changed
model id or dimension invalidates old rows. The cache service selects eligible
articles with missing or stale vectors, prepares bounded text through the
existing sanitizer, and applies EmbeddingGemma's document prefix
(`task: search result | text:`) after trimming input. Empty or insufficient
content is skipped, and the number of embeddings computed per run is capped.

**Alternatives considered:**

1. A file cache — rejected: cleanup and retention would need a separate path
   instead of cascading with the article.
2. Recompute every daily run — rejected: repeated native work is expensive on
   the target device (the spike measured ~45 s for 100 short texts).

**Rationale:** Keeping vectors in Room ties their lifetime to the article and
makes model/dimension invalidation explicit. `FloatArray` is small (768 floats,
about 3 KB) relative to 7-day retention.

**Consequences:** `ArticleEmbedder` stays generic; Step 5 owns input trimming,
prefixing and model-id/dimension stamping. Each run deletes rows from a
different model or dimension, and later steps must read vectors through the
repository's model-filtered query rather than `all()`, so stale rows can never
be reused even when more than one run's cap remains. Cache writes must be off
the main thread and the engine is already closed after each batch by D1/D4.
The 10-per-run cap means a large backlog is filled over several days. No
ranking or notification code depends on this table yet.
