# 2026-11-21 — Stream AI summaries as the model writes them

**Status:** Active

**Decision:** `ArticleSummarizer.summarize` now returns a cold
`Flow<SummaryResult>` instead of being a `suspend` function returning a single
result. `SummaryResult` gains `InProgress(text)` alongside `Success(text)` and
`Failure(error)`. `LiteRtArticleSummarizer` runs the existing engine/conversation
setup inside `flow { }`, emits `InProgress` for each accumulated token from
`sendMessageAsync`, and emits the terminal `Success`/`Failure` as before. The
article ViewModel is the flow's only collector: it writes `InProgress` text to
a new `summaryDraft` UI field, and writes `summary` (the value used for sharing
and the Room cache) only on terminal `Success`. The screen renders `summaryDraft`
while it exists, so the answer grows on screen like a chat assistant typing.
A failed generation clears the draft and restores the cached summary.

**Alternatives considered (API):**

1. Keep the `suspend` API and add an `onPartial: (String) -> Unit` callback —
   smaller diff and no new sealed variant, but it mixes a callback with a
   terminal result and makes streaming an optional side channel. Rejected in
   favor of one explicit streaming contract.
2. Keep the `suspend` API and animate the final text with a timer — produces a
   typing effect unrelated to actual generation, needs main-thread throttling,
   and would delay a result that is already complete. Rejected.
3. `Flow<SummaryResult>` (chosen) — the runtime already exposes a token Flow,
   so the interface matches the source, and terminal results stay distinct
   from partial text.

**Alternatives considered (mid-stream cleanup):**

1. Emit raw tokens and run `cleanOutput` only at the end — least code, but the
   `Resumo:` prefix, wrapping quotes and `**` markers could appear and then
   vanish. Rejected.
2. Apply the existing `cleanOutput` to each accumulated partial (chosen) — the
   stream is already clean, and the last `InProgress` text equals the terminal
   `Success` text, so there is no visible jump at completion. Empty partials
   are skipped. The per-token cost over a ~200-token summary is negligible.

**Alternatives considered (accessibility):** Marking the growing text as a
TalkBack live region was rejected: it would announce every token. The existing
single "Gerando resumo..." status remains the only announcement *as decided at
the time*. Superseded by [Loading icon replaces the generating status text](2026-11-21-loading-icon-replaces-the-generating-status-text.md): the visible
status is gone, and the icon's `ai_summary_loading` label is now the only loading
status exposed to TalkBack.

**Rationale:** The requested effect needs no new runtime or dependency — the
LiteRT Flow was already being collected into a `StringBuilder` and discarded.
Surfacing those emissions is the smallest honest implementation, and on-device
CPU generation provides a natural cadence without artificial animation.

**Consequences:** The interface change touches every `ArticleSummarizer` fake
and the summary, share, and detail ViewModel tests. Because the Flow is cold,
each collection runs inference; the ViewModel collects it exactly once and the
screen continues to observe `uiState`, so recomposition cannot restart
generation. This contract is documented on the interface and implementation.
Only terminal text is cached or shared, so partial text can never reach a share
sheet or the database. Text presented mid-stream is still generated content and
carries the same "Resumo gerado por IA" label; it is also incomplete until the
terminal result arrives. Cleaning each partial means the visible text is not
strictly monotonic: a forming prefix such as `Resumo` is stripped when `:` arrives,
so a brief shrink is possible. That is the accepted cost of never showing raw
preamble or markdown. Changing the model or cleanup rules changes both the
streamed and final text together. Dispatcher changes use
`flowOn(Dispatchers.Default)` rather than an inner `withContext`: a `flow {}`
builder must emit in its collector's context, and the initial `withContext`
version threw `Flow invariant is violated` on device, which the ViewModel
surfaced as `INFERENCE_FAILED`. A regression test exercises the real builder
with a missing model path to guard this. Manual verification of cadence and
TalkBack on a physical device is still pending.
