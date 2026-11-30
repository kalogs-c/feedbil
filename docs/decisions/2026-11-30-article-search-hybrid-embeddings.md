# 2026-11-30 — Article search: local text plus cached EmbeddingGemma vectors

**Status:** Active

**Decision:** Search is a two-pass hybrid. A local, case- and accent-insensitive
pass over the article title and feed excerpt runs on every keystroke and is the
complete fallback. After a 400 ms idle debounce, one query vector is embedded
with the existing EmbeddingGemma 2 Text 270M file using
`task: search result | query: …` and compared by cosine against the valid
`article_embeddings` rows for the current model id and dimension. Text matches
stay first; semantic similarity refines their order and appends at most six
related articles that text search missed. The semantic-only floor (0.78) and the
weights are provisional until device calibration.

Index coverage is filled by `SearchIndexCoordinator` in bounded sessions of
six batches of up to 10 vectors, triggered at app start, after a successful
refresh, and when the embedding model becomes ready. A session that finds
nothing left is a cheap no-op until a refresh forces a new check. The cache
service keeps its 10-per-run default for the daily recommendation. The model is
offered once in the search UI, independently of daily recommendations, and
reuses the existing embedding download slot and file validation.

**Alternatives considered:**

1. Semantic-only retrieval — rejected: the cache starts sparse (10 vectors per
   daily run) and on-demand embedding costs about 0.45 s per article, so a query
   would take minutes or silently miss most of the library.
2. Text-only search — rejected: it cannot find conceptually related articles
   (for example a Selic article for a "juros" query), which is the reason to use
   the model at all.
3. Embedding every missing article at query time — rejected: unbounded latency,
   battery and memory cost while the user types.
4. A WorkManager indexing chain — deferred: the in-process, bounded coordinator
   keeps the change small; it can move to WorkManager if coverage lags on device.

**Rationale:** The runtime, model, cache table and embedder already exist for
daily recommendations, so search reuses them without a second native stack. The
spike measured ~45 s for 100 short texts and only a small cosine separation
(0.871 related vs 0.839 unrelated), so the model is used as a precision reranker
and a bounded recall layer, not as the sole retriever. Text search is complete,
instant and works without a 165 MB download.

**Consequences:** Semantics improve only as vectors are backfilled; until then,
search is text-only with no error. The text index strips markup and decodes
entities, then keeps a bounded title and excerpt (300 and 600 characters); the
semantic side uses the same 320-character excerpt as the daily cache, not the
full article body. Search ignores the active feed/tag filter on purpose. The
semantic threshold, weights and the six-related cap need on-device evaluation
with real pt-BR queries before they are treated as final.
