# 2026-11-29 — Daily recommendations: EmbeddingGemma 2 Text 270M

**Status:** Active

**Decision:** Article and interest vectors come from the text-only
`litert-community/embeddinggemma-2-text-270m-litert-lm` model: file
`embeddinggemma-2-text-270m.litertlm`, **164,626,432 bytes**, Apache-2.0,
public (verified `gated: false`), 768-dim output with MRL truncation to
128/256/512. The app downloads it anonymously from the Hugging Face `resolve`
URL after explicit enablement, using the shared `.part` + expected-byte-count
transfer path. If that file ever becomes unavailable without a Hugging Face
account, the approved fallback is a user-provided model file; its enablement UI
belongs to the still-unapproved D3 gate and is not decided here. Cached vectors
record the model id and dimension; changing either invalidates them.

Article text is embedded with the `task: search result | text:` prefix and the
model's `normalize = true`, so ranking compares unit vectors. The interest side
is the weighted centroid of those article vectors, not a separate query text,
so no `task: search query | text:` embedding is made: a centroid has no text to
which a query prefix could be prepended. Input is trimmed before the prefix.

**Alternatives considered:**

1. Multimodal 740M (~485 MB) — rejected: feed content is text; the extra
   vision/audio encoders cost download size and RAM without improving ranking.
2. Gated `embeddinggemma-300m` — rejected: it needs an account, contradicting
   the no-account product constraint.
3. Bundling the model in `assets/` or import-only delivery — rejected: a
   ~165 MB APK is impractical, and a mandatory file-picker step adds friction
   when the anonymous download works.

**Rationale:** The text variant is small enough for a one-time opt-in download
and fits the existing transfer and validation machinery. The user explicitly
requires a user-provided file fallback if anonymous download is not possible.

**Consequences:** The download subsystem needs a second model identity and a
separate private file slot; the summary model selection, UI and cached
summaries stay unchanged. Engine lifetime and concurrency follow the runtime
decision (D1 in `DECISIONS.md`). The 768-dim default is kept for quality;
storage cost is ~3 KB per article under 7-day retention. `ArticleEmbedder`
takes plain text; Step 5 owns trimming and the task prefixes. Cache rows source
the model id from `ModelSpec`, not from the embedder's identity key. The
embedding download needs its own pt-BR notification strings when D3 enablement
lands, and the user-file import fallback stays deferred to D3.
