# 2026-11-29 — Daily recommendations: LiteRT-LM 0.20.0 embedding runtime

**Status:** Active

**Decision:** Use `com.google.ai.edge.litertlm:litertlm-android:0.20.0` and its
`EmbeddingEngine` for article/interests vectors, keeping one on-device runtime
for both embeddings and the existing Gemma summaries. The Kotlin Gradle plugin
moves from 2.2.10 to 2.4.21; KSP stays at 2.3.14 (it supports KGP 2.4.x), so
only `kotlin` in `gradle/libs.versions.toml` needed a version change. The
embedding engine uses `Backend.CPU(threadCount = 4)`, a writable `cacheDir`,
and `maxInputLength = 128`; no GPU/NPU backend is used.

**Alternatives considered:**

1. Keep LiteRT-LM 0.16.1 and add a separate LiteRT/MediaPipe embedding runtime —
   rejected: 0.16.1 has no embedding API, and a second native stack would
   duplicate tokenization, model delivery and memory cost.
2. Defer embeddings and rank lexically from LLM-derived topics — rejected:
   weaker personalization and topic labels would be inferred rather than
   grounded in interaction text.
3. LiteRT-LM 0.18.1 instead of 0.20.0 — both have `EmbeddingEngine`; 0.20.0 is
   the newest stable release and compiled and ran in the spike, so no older pin
   is needed.

**Rationale:** `EmbeddingEngine` is available from 0.17.0 onward; Kotlin
EmbeddingGemma 2 support is documented from 0.18.0, when async calls arrived.
The 2026-11-19 runtime pin could not run EmbeddingGemma, but the upgrade
compiles cleanly: `compileDebugKotlin`, all 727 JVM tests, `assembleDebug` and
`assembleRelease` pass with AGP unchanged at 9.5.1, and rssparser 6.1.2,
Coil 3.3.0, Media3 1.11.1 and WorkManager 2.12.0 are unchanged. On-device
summary generation with the new runtime is not yet verified; existing summary
features still need the usual user device check.

**Device spike (SM-S928B, text 270M CPU file, measured 2026-11-29):** warm
`initialize()` 683 ms; 100 short pt-BR texts 44.9 s for 768-dim output and
41.7 s for 128-dim output; peak native heap ~264 MB, peak Java heap ~30 MB.
Cosine similarity separated a related pair (0.871) from an unrelated sports
pair (0.839), and query/document prefixes scored 0.781. The gap is small for
short texts, so the ranker must use grounded thresholds rather than assume a
large semantic margin. Batching cost is high enough that each daily run must
cap the number of newly embedded articles.

**Consequences:** The older decision's LiteRT-LM 0.16.1 pin is superseded;
its Gemma 4 E2B model choice and anonymous download remain active. Summary
features are unchanged. Embedding vectors must be computed on a background
thread, serialized, and the engine closed after a batch so it is not resident
while the LLM engine runs. The daily worker inherits a bounded embedding budget
from the spike numbers.
