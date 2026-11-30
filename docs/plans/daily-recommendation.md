# Daily personalized article recommendation

**Status:** Approved 2026-11-23. Steps 1–11 completed 2026-11-30.
Post-completion review fixes are recorded in `docs/changelog.md`.
D1–D13 are approved and recorded.
Baseline at planning time: 503 JVM tests passing.

> Active plan. Update the step checkboxes below as work progresses; `STATE.md`
> carries the current pointer. On completion, add one short entry to
> `docs/changelog.md` and one status line in `ROADMAP.md`.

**Product goal:** once a day at **08:30**, Feedbil tries to recommend one
article the user has not opened yet. The recommendation is delivered as an
Android notification titled **"Bom dia Feedbil"**. Its body is a short,
AI-generated explanation of why the article may interest the reader, and
tapping the notification opens that article inside Feedbil. There is no
Daily Briefing screen in this feature; the notification is the experience.

The recommendation must be personalized rather than simply the newest
article. EmbeddingGemma supplies semantic article/interest representations;
the existing on-device LLM writes the explanation. The feature must skip
the day when no candidate is good enough, when the explanation cannot be
generated honestly, or when the user has not enabled notifications.

**Out of scope for this feature (do not implement now):** saving/bookmarking
articles, explicit thumbs up/down feedback, multiple recommendations per
day, a Daily Briefing screen, topic clustering, a full recommendation history
UI, related-article recommendations, remote AI calls, and model management
beyond the one embedding model needed here. The ranking code should leave
room for these without adding their abstractions now.

### Findings from the existing project (2026-11-23 audit)

> Snapshot at planning time. Step 1 supersedes the LiteRT-LM/Kotlin findings;
> see the runtime decision in `DECISIONS.md` for the verified versions.

- **Storage:** Room schema v8 (`app/schemas/.../8.json`). Entities are
  `feeds`, `articles`, `tags`, `feed_tags`, `chapters`, and
  `playback_positions`. `ArticleEntity` already carries `lastReadAt`,
  `summary`, `audioUrl`, and `imageUrl`. There are no recommendation or
  embedding tables. Exported schemas and hand-written migrations are
  mandatory; no destructive fallback.
- **Interaction data:** the only explicit per-article signal is `lastReadAt`,
  written when the detail screen opens an article (`ArticleDetailViewModel`
  `markRead`). `playback_positions` adds an audio-position signal for
  podcasts. There is no save/bookmark, no positive/negative feedback, no
  dwell time, no scroll depth, and no impression/click record for
  recommendations. The recommendation tap will be the first new event.
- **AI:** `ArticleSummarizer` is a small interface over LiteRT-LM;
  `LiteRtArticleSummarizer` owns one Gemma 4 E2B engine and serializes
  native calls. `SummaryInputBuilder` extracts sanitized article text and
  `SummaryPromptBuilder` owns the pt-BR prompts. `ModelManager` downloads
  one hard-coded model file from Hugging Face into `filesDir`.
- **Embeddings:** there is no embedding code, model, cache, or dependency.
  More importantly, the pinned `com.google.ai.edge.litertlm:litertlm-android:0.16.1`
  AAR contains no embedding classes (`EmbeddingEngine`/`computeEmbedding`).
  The pinned runtime therefore cannot run EmbeddingGemma, and the project's
  Kotlin 2.2 toolchain cannot read LiteRT-LM releases that currently expose
  it. This is the main technical risk and the first decision to resolve.
- **Background work:** WorkManager is already used for opt-in periodic feed
  sync and model downloads, with `FeedbilWorkerFactory`, notification channels
  and one-time `POST_NOTIFICATIONS` rationales. Feed refresh runs once on launch
  only when background sync is off; with it on, the periodic worker is the
  automatic refresh path and the manual action remains. Navigation uses plain
  string routes in `FeedbilNavHost`; the article detail route already takes an
  `articleId`.
- **Architecture:** single `:app` module, manual construction in
  `AppContainer`, UI → ViewModel → repository, with small pure domain helpers
  for testable rules. Keep this shape: no new module or DI framework.
- **Retention:** 7 days and 100 articles per feed, newest-first by count trim. A candidate
  pool must respect retention, and recommendation/embedding rows must
  disappear with their article.

### Decision gates for this feature

Resolve each gate with the user before the step that needs it, and record the
approved choice in `DECISIONS.md`. Recommendations below are proposals, not
decisions.

| Gate | Needed before | Options | Recommendation |
| --- | --- | --- | --- |
| **D1 — Embedding runtime** | Step 1 | (a) Upgrade LiteRT-LM to a release with an embedding API, which required a Kotlin upgrade (AGP unchanged) and re-verifying the rssparser, Coil, and summary pins. (b) Use a separate maintained on-device embedding path (for example MediaPipe/TFLite) with EmbeddingGemma and its tokenizer. (c) Defer embeddings: derive topics with the existing LLM and rank lexically. | Prove (a) with a time-boxed spike. If the toolchain cascade is too large, evaluate (b) before accepting (c). Do not merge feature code until the spike builds and runs on a device. |
| **D2 — Embedding model and delivery** | Step 1 | Text-only EmbeddingGemma 2 270M (~165 MB, 768-dim) vs multimodal 740M (~485 MB); bundle vs anonymous on-demand download. | Use the text-only model: feed content is text. Deliver it with the existing anonymous-download pattern, after explicit enablement, with the same `.part` + size validation rules. Record the URL, byte count, license, and output dimension. |
| **D3 — Enablement and notification permission** | Step 9 | (a) Default-on, requesting `POST_NOTIFICATIONS` at launch. (b) A minimal "Recomendação diária" entry in the existing three-dots menu that explains the feature, requests permission, and starts the model download. (c) No scheduling until permission is granted. | (b), because a ~165 MB model plus daily notifications need consent. If you want zero new UI, (a) with a launch rationale dialog is the fallback. Persist the choice; never re-prompt after a denial. |
| **D4 — Recommendation history** | Step 2 | (a) Room table keyed by `articleId` with cascade delete and delivery/open timestamps. (b) A history table without a foreign key that survives article deletion. (c) One preference value holding the last article id. | (a): 7-day retention makes permanent history unnecessary, and the unique `articleId` prevents repeats. Document the deletion behavior. |
| **D5 — Refresh before recommending** | Step 8 | (a) Use only stored articles. (b) Best-effort `FeedRefreshService` refresh at the start of the daily run, ignoring failures. (c) A separate periodic refresh worker. | (b), with a bounded time budget and no network constraint on the worker, so offline still falls back to stored articles. This is a deliberate new background network use and must be recorded. |
| **D6 — Explanation failure** | Step 7 | (a) Skip the notification. (b) Send a generic non-AI explanation. (c) Send with only the title. | (a). The request explicitly forbids empty or misleading notifications; a generic line is a product fallback, not an AI explanation. |
| **D7 — Embedding cache** | Step 5 | (a) Room table with a `FloatArray` serialized as a BLOB, model id, dimension, and cascade delete. (b) A file cache. (c) Recompute every run. | (a): it keeps cleanup and invalidation with the article, and a 768-float vector is small. |
| **D8 — Interaction signals and weights** | Step 3 | (a) Use only existing data: opens (`lastReadAt`), recommendation opens, and podcast progress; treat opens as weak. (b) Add new dwell-time/reading-completion tracking. (c) Add save and explicit feedback first. | (a) now. “Reading” cannot currently be distinguished from “opening”; do not add tracking or save/feedback in this feature. Model signals as an extensible type so (b)/(c) remain cheap later. |
| **D9 — Background scheduler** | Step 10 | (a) WorkManager one-time work that reschedules itself for the next local 08:30. (b) WorkManager periodic 24-hour work. (c) `AlarmManager` exact alarms. | (a). Periodic work drifts and does not target 08:30; exact alarms add permission and battery policy complexity. 08:30 remains best-effort and must be documented as such. |
| **D10 — LLM availability** | Step 7 | (a) Skip the recommendation when the summary model is absent or failed. (b) Silently download the ~2.6 GB model in the background. (c) Send a non-AI explanation. | (a). Never start a large download silently. The user can install the model from an article screen; the feature resumes on later days. |

### Implementation steps

Each step must leave the app buildable, keep existing behavior working, and
add deterministic JVM tests. The manual device checks are run by the user,
because native model inference and notification timing cannot be proven by
JVM tests.

- [x] **Step 1 — Spike the embedding runtime and model (D1, D2).**
  **Scope:** a time-boxed spike, not production feature code. Confirm which
  LiteRT-LM or alternative API can load the chosen EmbeddingGemma file with
  the current or a controlled upgraded toolchain. Measure model load time,
  time to embed ~100 short texts, and peak memory on the target device.
  Check cosine similarity sanity: two related local-AI texts should score
  higher than an unrelated sports text. Confirm the public download URL,
  byte count, license, and output dimension.
  **Outcome:** an approved runtime/model decision recorded in `DECISIONS.md`,
  or a clear stop-and-replan outcome.
  **Verify:** current JVM tests and debug/release builds still pass after any
  dependency/toolchain change; the spike runs on a physical device and its
  numbers are recorded. Delete throwaway spike code before proceeding.

- [x] **Step 2 — Recommendation history storage (schema v10, D4).**
  **Scope:** add a `recommendations` entity/table (article id with cascade,
  selected/delivered/opened timestamps, generated explanation, applied score
  or skip reason for debugging), DAO, domain model/mappers, and a small
  `RecommendationRepository` with methods to record, query, and mark
  delivery/open. Keep `ArticleRepository` focused on feed data rather than
  growing it into a catch-all. Add `MIGRATION_9_10` (v9 was already taken by
  downloads) and export the schema. No scheduler, notification, or ranking code.
  **Outcome:** the app can durably remember what was recommended and whether
  it was delivered or opened, so duplicates and retries are safe.
  **Verify:** storage tests for insert, duplicate `articleId`, cascade delete,
  timestamps, and the v9→v10 migration preserving existing data; full suite
  and debug build pass.

- [x] **Step 3 — Interaction model and interest profile (D8).**
  **Scope:** pure domain types for an interaction (article, feed, timestamp,
  signal type and weight) and a builder that turns the last 7 days of
  interactions into a weighted interest profile with exponential time decay
  (start with a 3-day half-life). Include opened, opened-from-recommendation,
  and meaningful podcast-progress signals. The profile exposes an
  `InsufficientHistory` result for cold start. Article vectors are injected
  through a small interface so this step can use fakes.
  **Outcome:** a deterministic, testable personalization layer that does not
  depend on Android, Room, or native inference.
  **Verify:** unit tests for weights, decay at 0/3/7 days, recommendation
  opens, podcast progress, normalization, zero/missing vectors, and the cold
  start threshold.

- [x] **Step 4 — Embedding inference wrapper and model delivery (D2).**
  **Scope:** add an `ArticleEmbedder` interface and an on-device
  implementation for the approved EmbeddingGemma model. Generalize the
  single-model `ModelManager` into a spec-driven downloader (file name, URL,
  expected bytes) without duplicating the `.part`/size-check logic; keep the
  existing summary model behavior and UI unchanged. The embedding engine is
  lazy, off the main thread, serialized, and closed after a batch so it is not
  resident while the LLM engine runs. Map native/ABI/memory/inference failures
  to typed errors.
  **Outcome:** the app can compute a text vector on device and reports
  embedding failures safely.
  **Verify:** model-spec/download tests, typed failure tests with fakes, all
  existing summary tests unchanged, debug/release builds pass, and a device
  smoke test embeds real text and reports time/memory.

- [x] **Step 5 — Embedding cache pipeline (schema v11, D7).**
  **Scope:** add an `article_embeddings` table (article id primary key and
  cascade, model id, dimension, vector BLOB, created time), DAO/repository,
  and a service that selects eligible articles with missing or stale
  embeddings, prepares bounded text through the existing sanitizer, computes
  in batches, and stores results. A changed model id or dimension invalidates
  old rows. Empty/insufficient content is skipped, not embedded. Cap the
  number of embeddings computed per run so a large first run cannot stall the
  worker; the rest are completed on later runs. Add `MIGRATION_10_11` and
  export the schema.
  **Outcome:** each eligible article has one reusable semantic vector; later
  daily runs avoid recomputation.
  **Verify:** tests for missing/stale selection, cache reuse, model-version
  invalidation, malformed vectors, empty content, cascade delete, and the
  v10→v11 migration; fake embedder only.

- [x] **Step 6 — Candidate selection and ranking (pure).**
  **Scope:** implement `RecommendationRanker` over candidates that are
  unread, retained, not recently recommended, and have enough text for an
  explanation. Score a weighted combination of semantic similarity to the
  interest profile, recency, novelty/feed diversity, and content quality.
  Use a 0.70 relevance threshold and deterministic tie-breaking (newer
  publication, then smaller article id). Cold start
  uses a recency/quality/diversity fallback with no semantic term, and still
  skips when the candidate is weak. Return either a selected article with a
  score breakdown or a typed `SkipReason`.
  **Outcome:** one explainable candidate or an explicit skip, not a random
  newest article.
  **Verify:** unit tests prove that an on-topic older article beats a newer
  off-topic one, read and recently recommended articles are excluded, empty
  content is excluded, cold start works, below-threshold yields `Skip`, and
  tie-breaking is stable. Use deterministic fixtures and hand-built vectors.

- [x] **Step 7 — Explanation and notification text (D6, D10).**
  **Scope:** add a pt-BR recommendation prompt that receives only the article
  title, a bounded excerpt, and grounded interest context — up to three
  titles/feed names from the strongest recent interactions, not invented
  topic labels. Budget 28 model words so the framed body stays at 30 words,
  with a ~60-token cap. Reuse the existing LiteRT inference path
  rather than building a second one; if the `ArticleSummarizer` name becomes
  misleading for recommendation text, rename it in one small refactor. Treat
  article text as data so embedded instructions cannot redirect the model.
  A pure `NotificationContentBuilder` supplies the localized "Bom dia Feedbil"
  title and the generated body. The explanation is framed as a suggestion ("pode interessar"), never as a verified fact.
  Missing content, absent model, empty output, or inference failure yields
  no notification.
  **Outcome:** honest, localized notification text or an explicit skip.
  **Verify:** prompt-builder tests for length bounds, injection resistance,
  pt-BR instruction, and excerpt truncation; content-builder tests for the
  string resource title; failure tests prove no content is produced for
  empty/failed results. No device inference is required for these tests.

- [x] **Step 8 — Daily recommendation orchestrator (D5, D10–D12).**
  **Scope:** a UI-independent `DailyRecommendationService` that attempts a
  bounded best-effort refresh (D5), builds the profile, ensures embeddings,
  ranks, generates the explanation, and persists the selection/delivery state.
  Persist the selection before returning `Ready`, so a process death between
  selection and notification leaves a recoverable pending record rather than
  forcing a new ranking. It must be idempotent for the same local day, return
  a typed result (`Ready`, `Skipped(reason)`, `Failed(reason)`), and never
  notify from inside this service. Wire its dependencies through
  `AppContainer`.
  **Outcome:** one testable end-to-end recommendation pipeline with no
  scheduling or Android notification side effects.
  **Verify:** fake-driven integration tests for success, cold start, all-read,
  no-content, below-threshold, duplicate/day-already-processed, refresh
  failure, embedding failure, LLM failure, and an article deleted between
  selection and persistence. Assert that failure paths do not create a
  deliverable recommendation.
  Completed 2026-11-29: `DailyRecommendationService` is wired in `AppContainer`
  with no notification side effect. Same-day retries are allowed before 11:00
  local and closed after it (D11); stored podcast progress uses the latest
  position past one minute (D12). The suite has 819 JVM tests, all passing.

- [x] **Step 9 — Notification delivery and tap navigation (D3).**
  **Scope:** create a dedicated notification channel, post the recommendation
  with the localized title/body and an existing monochrome small icon, and use
  an immutable `PendingIntent` that opens `MainActivity` with the article id.
  Before posting, re-check that the article still exists and is still unread;
  if not, skip. Use a stable notification id per recommendation so a retry
  replaces the notification instead of duplicating it. Handle cold start and
  `onNewIntent`; navigate to `FeedRoutes.articleDetail(articleId)` once and
  record the recommendation's opened time. Request `POST_NOTIFICATIONS` only
  through the approved enablement flow (runtime request on API 33+); if denied
  or blocked, do not schedule or post and do not nag. Never post a blank body.
  **Outcome:** tapping the notification opens the exact article, and denied
  permission degrades cleanly.
  **Verify:** Robolectric/JVM tests for channel creation, notification title
  and content, pending-intent extras, duplicate-intent handling, and
  permission-denied behavior; Compose/navigation test where feasible. Device
  check for cold/warm/background taps and back-stack behavior.
  Completed 2026-11-29: D3 is a Settings-page opt-in with a one-time rationale,
  permission request and embedding download. `DailyRecommendationNotifier` posts
  on its own channel with an immutable per-article intent; `DailyRecommendationDelivery`
  re-checks the article and marks delivery only after posting. Taps navigate once
  and record `markOpened`. A temporary app-start trigger runs until Step 10.
  The suite has 848 JVM tests, all passing.

- [x] **Step 10 — WorkManager scheduling at 08:30 (D9).**
  **Scope:** add a pinned WorkManager dependency compatible with the current
  Kotlin toolchain. Implement a pure `NextRunCalculator` for the next local
  08:30 (same day if still ahead, otherwise tomorrow; handle DST gaps and
  overlaps explicitly). Schedule one unique one-time work item with an initial
  delay; the worker calls the orchestrator, posts a notification only for
  `Ready`, then always enqueues the next day's run. Ensure scheduling on app
  start is idempotent and keeps an existing chain (`KEEP`). Skips and
  failures end with `Result.success()` and no retry storm; no notification is
  produced on those paths.
  **Outcome:** one daily attempt near 08:30 that survives process restarts
  and does not create duplicate chains.
  **Verify:** unit tests for before/after 08:30, midnight, DST, timezone
  change, and idempotent scheduling; worker tests for Ready/Skip/Failure all
  rescheduling exactly once. WorkManager test dependency if compatible, plus
  a device check of actual delivery timing, Doze delay, reboot, and force-stop
  behavior.
  Completed 2026-11-29: WorkManager 2.12.0 and `work-testing` were already pinned
  and verified, so no new dependency was needed. A pure `NextRunCalculator`
  targets the next local 08:30, resolving DST gaps and overlaps deterministically.
  App start enqueues uniquely named one-time work with `KEEP`, except when the
  persisted zone or DST offset changed (then `REPLACE`); re-enabling always uses
  `REPLACE`. (Superseded 2026-11-30: the chain now stores its absolute target and
  never replaces a due or running request; see `docs/changelog.md`.) The worker uses `APPEND` for its successor (`KEEP` would drop it
  while the worker is still running); a generation token in the work input
  prevents a cancelled worker from appending to a replaced chain. It skips work
  when disabled or when the
  notification permission is revoked, posts only `Ready`, ends every path with
  `Result.success()` and reschedules once. A retryable outcome before 11:00 gets
  a same-day retry 30 minutes later, giving D11 a real trigger; an absent summary
  model is terminal (D10). Disabling cancels the chain. The suite has 875 JVM
  tests, all passing.

- [x] **Step 11 — Hardening, edge cases, documentation, and device review.**
  **Scope:** walk the edge-case matrix below, clean up stale recommendation
  and embedding rows, and ensure no path can post an empty, duplicate, or
  misleading notification. Update `LIMITATIONS.md` (08:30 is best-effort,
  model size/RAM, background network use, notification permission, retention
  effects) and `DECISIONS.md` (all approved gates). Add the final test count.
  **Outcome:** the feature is complete for the MVP, documented, and ready for
  a user device review.
  **Verify:** full JVM suite passes; debug and release APKs assemble; the
  user runs the manual checklist (enablement, permission denial, download,
  first run, next-day run, tap from cold/warm/background, no-candidate day,
  offline day, process death, duplicate prevention, TalkBack on the
  notification, memory/performance). No item is marked passed without an
  actual result.
  Completed 2026-11-30: startup now deletes undelivered, unopened selections
  from earlier local days (D13), so their articles can be recommended later;
  delivered history and embedding cascades are unchanged. Delivery marks the row
  before posting and clears it on a refused post, so a crash cannot leave a
  posted row that startup would mistake for stale. Skip reasons stay in the typed
  result and a worker log line rather than the unused table column. Added
  storage coverage for stale cleanup, delivery ordering and combined retention
  cascades, plus a service test that a delivered row is never recovered as
  pending. The suite has 879 JVM tests, all passing; the manual device checklist
  remains user-run.

### Edge-case acceptance matrix

| Situation | Required behavior |
| --- | --- |
| No interaction history | Cold-start fallback: recent unread articles from subscribed feeds, ranked by recency/quality/diversity; skip if nothing is strong enough. |
| No unread candidates / all read | Skip the day; no notification. |
| No candidate above threshold | Skip the day; do not recommend the newest article just to fire. |
| Article already recommended | Exclude it; record the skip reason. |
| Article opened after selection but before delivery | Re-check before posting and skip; never notify about an article the user has just read. |
| Article deleted or pruned before delivery | Skip; do not post a notification that cannot open. |
| Missing or insufficient article text | Exclude from candidates and never generate an explanation from absent content. |
| Embedding model missing/unavailable | Skip; no recommendation generated. The next run retries after availability. |
| Summary LLM missing/failed/empty output | Skip; no notification, no silent large download, no fabricated text. |
| User denied notification permission | Do not schedule/post; keep the feature disabled without repeated prompts. |
| Offline at 08:30 | Best-effort refresh fails; use stored articles and continue. |
| WorkManager delayed (Doze/battery) | Deliver later the same morning if still valid and before 11:00; after that the day is skipped. Never deliver two recommendations for the same local day. |
| Notification tapped twice / app already open | Navigate once to the same article; do not stack duplicate destinations. |
| Timezone or DST change | A zone-id change re-targets the next local 08:30 on the next app start without cancelling a due or running attempt; a DST offset change leaves the absolute target in place. Enforce at most one recommendation per local calendar day. |
| Process death mid-run | Persist selection before notification and use a stable notification id; a pending delivery is completed on retry, with no duplicate notification. A crash after the delivery mark but before the post loses that day's notification by design (D13). |

### Testing and documentation for this feature

- Add unit tests with the feature, not afterwards: signal weights/decay,
  cold-start threshold, candidate eligibility, ranking/threshold, prompt
  bounds, notification text, next-run calculation, and worker rescheduling.
- Use deterministic fake embedders, fake summarizers, fixed clocks, and
  controlled article fixtures. Never depend on live feeds, the real model, or
  the real clock in CI.
- Keep database tests on the JVM with Robolectric, following
  `StorageTestSupport`; every schema change ships an exported schema and a
  migration test.
- Device-only checks: real embedding quality/latency/memory, real LLM
  explanation, actual 08:30 delivery under Doze, notification tap from all app
  states, and TalkBack. These are run by the user and recorded in
  `ROADMAP.md`/`LIMITATIONS.md`.
- Update the step checkboxes here and `STATE.md` as each step completes, add
  a file in `docs/decisions/` for every gate, and update
  `LIMITATIONS.md` for known constraints. Do not duplicate their content.
