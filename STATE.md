# Current state

**Updated:** 2026-12-05

## Where the project is

The eight MVP milestones are complete (2026-11-19). Everything after that is
post-MVP work, recorded in `docs/changelog.md`; decisions that still bind the
code are indexed in `DECISIONS.md`.

Last completed work: the user rewrote both on-device summary prompts in
`SummaryPromptBuilder.kt`. The reading prompt now asks for 1–2 direct sentences
with concrete facts and a strict "do not merely rephrase the title" rule; the
sharing prompt keeps its one-or-two-sentence, 20–35-word target. Both keep the
grounding and prompt-injection rules. `SummaryPromptBuilderTest` assertions were
updated twice to follow the edited wording; the full JVM suite (1016 tests)
passes, the debug APK assembled and was installed and launched on SM-S928B with
an empty crash buffer. Not committed; the new output length was not verified
with the real model on device.

Previously: multiple daily recommendation schedules (D14). The feature
now stores up to ten user-chosen times, each repeating daily, with one
independent WorkManager request per slot occurrence. A late or retrying slot no
longer blocks another; retries align to the 30-minute grid and stop at 2h30 or
30 minutes before the next slot. The notification greeting is chosen at delivery
time ("Bom dia" 03:00–12:59, "Boa tarde" 13:00–18:59, "Boa noite" 19:00–02:59).
Progress is derived from recommendation rows inside `[slot, nextSlot)`; the day
store, the fixed 08:30 chain and the 11:00 cut-off are gone, with no schema
change. The Settings page has an add-time row, a schedule list with a
last-schedule guard, a 24-hour dial dialog and a plural summary. The full JVM
suite (1016 tests) passes. Not committed; device review of the list, dialog,
TalkBack and multi-slot delivery is pending.

Previously: the playback notification now opens the episode that is
currently in the player. `PlaybackIntents.sessionActivity` puts the article id
into the existing `MainActivity` extra, and `PodcastPlaybackService` retargets
the same PendingIntent token on every media item change; playback continues
because the detail screen adopts the live player snapshot. A null or
non-numeric media id keeps opening the article list. The notification intent
carries a playback-specific action so it cannot share a PendingIntent token with
the feed-sync notification. Four intent tests were added; the full JVM suite
(967 tests) passes with `--no-configuration-cache` (an environment-stale JVM
path broke the configuration cache). The debug APK assembled, was installed and
launched on SM-S928B with an empty crash buffer. Not committed; user
verification of the notification tap is pending.

Previously: releases are now built from version tags instead of every
`main` push. `.github/workflows/release.yml` triggers on `v*` tags (or a manual
dispatch on the tag), rejects anything but `vMAJOR.MINOR.PATCH`, takes
`versionName` from the tag and `versionCode` as `major*10000 + minor*100 +
patch`, and publishes one GitHub Release per tag with `feedbil-<version>.apk`.
`make_latest` keeps `/releases/latest` pointing at the newest release; the
shared `latest` release is retired. The version/regex script was exercised in
bash for normal, zero-padded and malformed tags; no CI run yet. Deleting the
old `latest` release and tag, and pushing the first real tag, are manual steps.
Decision recorded in `docs/decisions/`; README and `LIMITATIONS.md` updated.

Previously: relative inline article images. `<img src>` values that
are root-, path- or protocol-relative resolve against the article's validated
link and are revalidated as absolute HTTP(S) URLs before Coil loads them;
absolute images are unchanged; relative fragment/query placeholders and
directory references are dropped. Ten regression tests were added. The full JVM
suite (963 tests) passes and the debug APK assembles. The APK was installed and
launched on SM-S928B with an empty crash buffer; not committed. User verification
of the reported feed is pending.

Previously: the Vantage reader refinements after device review. Search
is again a fully transparent top-bar field; tag-filter chips use the previous
32 dp layout and 8 dp gaps; the primary accent returned to the original mint
(`#9CD3B3` with `#073822` foreground). The Vantage blue-black surfaces, steel
text and rules, Geologica type scale, list bands, em-dash metadata and summary
panel remain. The full JVM suite (953 tests) passes; both
APKs assemble; the debug APK was installed and launched on SM-S928B. Committed
as five micro-commits (theme, list, detail, search, docs).

Previously: the Vantage reader pass. The list gained 16 dp gutters, blue-black
date panels, quieter labels, hairline rows, Geologica reading line height and
medium unread titles. Article detail gained the four 10 dp steel corner ticks,
4 dp images, a flat summary panel, lighter feed headings, left-rule quotes and
row-ruled tables.

Previously: the OLED-first Vantage theme foundation. True black remains the main
background and surface; blue-black containers and steel ink/rules form the
shared palette. Geologica is bundled offline at display weight 300 with the
`SHRP` axis and body weight 400. The theme supplies 4 dp shapes, flat surfaces
and contrast-tested roles. Details: `docs/decisions/`.

Previously: hybrid article search. A search icon in the article list top bar
opens an inline field. A local accent-insensitive pass over title and feed
excerpt returns results on every keystroke; after a 400 ms pause one
EmbeddingGemma query vector reranks those matches and appends up to six related
articles from cached vectors. Search stays text-only when the model or vectors
are missing, offers the existing 165 MB embedding download once, and fills
vectors in bounded sessions at app start, after manual refresh and when the
model becomes ready. Hybrid ranking, the coordinator, the semantic searcher and
the ViewModel states have JVM tests; the previous full suite (950 tests) passed.

Previously: daily-recommendation review fixes. Notification posting now
goes through one helper: before Android 13 it reads the app-level notification
switch instead of the nonexistent runtime permission, so the opt-in works on API
26–32. Delivery also treats a disabled "Recomendação diária" channel as blocked
and skips inference. The 08:30 chain now persists its absolute target; app start
keeps a due or running request instead of replacing and cancelling it, and only
re-targets a future request after a zone-id change (a DST offset change no longer
moves it). The prompt's 28-word budget is one constant shared with the 30-word
body cap, and a lowercase "Pode interessar" prefix is normalized. A separate
behavior-neutral pass split the worker and collapsed repeated service branches.
The full JVM suite passes (905 tests, zero failures), both APKs assemble, and the
debug APK cold-launched on SM-S928B (`adb-RXGYA03WJ2N-zAwbAR._adb-tls-connect._tcp`,
634 ms) with an empty crash buffer. Not committed; the user will re-test. The next
task is unchanged below.

Previously: presentation-only tweak to the `ic_stat_feedbil` status-bar
icon. The "f" and "b" now share a baseline and are centered in the 24×24 viewport;
the "b" bowl was moved down onto the baseline so it reads as a lowercase "b"
instead of a ring around the middle of the stem. Only XML well-formedness was
checked; no build or device render was run.

Previously: rapid back/hamburger hardening with Feeder-style responsiveness.
User back and save-completion pops now run through the destination-scoped
`dropUnlessResumed` guard and `popBackStackAboveRoot()`, so a stale event cannot
empty the NavHost. The hamburger responds immediately during navigation
transitions; a one-flight job and settled-state checks still prevent competing
drawer animations. `NavHost` uses spring fades instead of the default 700 ms
tween. Independent simplify and correctness reviews completed; their findings
were addressed, including guarding save-completion pops. The low-severity
pre-existing forward double-tap issue remains deferred. The full JVM suite passed
(893 tests, zero failures), and the debug APK assembled, installed and
cold-launched on SM-S928B (`192.168.15.2:44453`, 698 ms); the process is alive and
the crash buffer is empty. Not committed; the user will test the rapid menu →
back → hamburger sequence. Next task: not yet selected.

Previously on 2026-11-30: manual-refresh jank fix, scope A+B without Paging. Feed
fetches stayed bounded and parallel while article writes and `markFetched()`
stayed serial; storage now diffs metadata before writes and the list memoizes
date groups. The user confirmed the installed build works.

Previously on 2026-11-30: removed unread-first count retention. `ArticleDao.trimToLimit`
now keeps the newest `maxArticlesPerFeed` by `publishedAt DESC, id DESC`,
regardless of read state, to stop the refresh cycle where read articles were
trimmed, reinserted from the feed as unread rows, and lost attached state. Tests
were updated and a same-timestamp/id tie-breaker test was added. The decision is
recorded in `docs/decisions/2026-11-30-retention-count-trim-date-only.md`, and the
old read-tracking decision is marked partly superseded for count-trim ordering.
Targeted storage/repository tests and `com.kalogsc.feedbil.data.*` unit tests
passed (exit 0). Debug APK was assembled, installed, and launched on SM-S928B
(`adb-RXGYA03WJ2N-zAwbAR._adb-tls-connect._tcp`). Not committed; user will test.

Previously on 2026-11-29: Step 11 of the daily-recommendation plan — hardening and
close-out. Startup now deletes undelivered, unopened recommendation rows from
earlier local days (D13), so their articles can be recommended later; delivered
history stays and embedding rows still cascade with retention. Delivery is now
marked before posting (and the mark cleared if the post fails), so a crash cannot
leave a posted row looking stale. Skip reasons stay typed results plus a worker
log line, and a mid-process timezone change is applied at the next launch. New
storage and service tests cover stale cleanup, delivery ordering, combined
retention cascades and delivered-row idempotence. The suite has 879 JVM tests,
all passing, and both APKs assemble. Steps 1–11 are committed; the Step 11 APK
was installed and launched on SM-S928B before commit, and the device checklist
remains user-run.

Previously on 2026-11-29: Step 10 of the daily-recommendation plan — isolated
WorkManager scheduling. A pure `NextRunCalculator` targets the next local 08:30
and resolves DST gaps/overlaps. App start enqueues uniquely named one-time work
with `KEEP` unless the stored zone/DST offset changed; re-enabling uses
`REPLACE`. The worker appends exactly one successor on every
path, guarded by a generation token so a cancelled worker cannot append to a
replaced chain. It skips work when disabled or permission was revoked, posts only `Ready`,
finishes skips/failures with `Result.success()` and gives retryable days a
same-day retry 30 minutes later before the 11:00 cut-off (D11). An absent
summary model is terminal (D10) and disabling cancels the chain. WorkManager
2.12.0 and `work-testing` were already pinned, so no dependency change was
needed. The temporary app-start runner is gone. The suite had 875 JVM tests,
all passing, and both APKs assembled.

Previously on 2026-11-29: Step 9 of the daily-recommendation plan — notification
delivery, D3 enablement and tap navigation. A new Settings entry mirrors
background sync: an on/off switch, one-time rationale, `POST_NOTIFICATIONS`
request and embedding-model download, with denials persisted and no re-prompt.
`DailyRecommendationNotifier` posts the localized "Bom dia Feedbil" body on a
dedicated channel with an immutable, stable per-article intent;
`DailyRecommendationDelivery` re-checks the article before posting and marks it
delivered only afterwards. Notification taps navigate once to the article and
record `markOpened`. Its temporary app-start trigger was replaced in Step 10.
The suite had 848 JVM tests, all passing, and both APKs assembled.

Previously on 2026-11-29: Step 8 of the daily-recommendation plan — the
UI-independent `DailyRecommendationService`. It does a bounded best-effort
refresh (D5), fills embeddings, builds the profile from existing signals
(D8/D12), ranks, checks that the summary model is present (D10), generates one
suggestion and persists a pending `Recommendation` before returning `Ready`.
Day state is local: failures before 11:00 are retryable, after 11:00 the day is
closed, and a pending selection is recovered even after the cut-off (D11). Fake
tests cover success, skips, failures, retries, timezone and crash recovery. The
suite has 819 JVM tests, all passing, and both APKs assemble.

Previously on 2026-11-29: Step 7 of the daily-recommendation plan — explanation
and notification text. `RecommendationPromptBuilder` builds a bounded pt-BR
prompt from the title, a 400-character excerpt and up to three grounded
interests; `RecommendationExplanation` maps model results to a suggestion-framed
sentence or a typed skip (D6/D10); `NotificationContentBuilder` requires a
non-blank localized title and body. The existing `ArticleSummarizer` is reused
unchanged. The suite had 794 JVM tests, all passing.

Previously on 2026-11-29: Step 6 of the daily-recommendation plan — a pure
`RecommendationRanker`. It filters unread, not-recently-recommended, substantial
candidates among the retained articles supplied by callers, scores semantic
similarity (warm profile only), recency, feed novelty and text quality, applies
the recalibrated 0.70 threshold and deterministic tie-breaking, and returns a
selected article with a score breakdown or a typed skip reason. The suite has
782 JVM tests, all passing, and both APKs assemble. The threshold decision is in
`DECISIONS.md`.

Previously on 2026-11-29: Step 5 of the daily-recommendation plan — the embedding
cache pipeline. A v11 `article_embeddings` table (article id, cascade, model id,
dimension, BLOB vector) plus repository, text builder and service cache bounded,
task-prefixed article vectors; model/dimension changes make rows stale and at
most 10 vectors are computed per run. The suite has 772 JVM tests, all passing,
and both APKs assemble. D7 is recorded in `DECISIONS.md`.

Previously on 2026-11-29: Step 4 of the daily-recommendation plan — the embedding
inference wrapper and spec-driven model delivery. `ModelManager` now uses one
`ModelDownloadSlot` per model spec, so the embedding model has its own private
file, transfer id `-2` and state while summary behavior is unchanged.
`ArticleEmbedder` / `LiteRtArticleEmbedder` create and close an engine per batch
and return typed failures. A temporary debug activity proved the production
wrapper on SM-S928B: 768-dim vector in 819 ms; it was removed afterwards. The
suite has 754 JVM tests, all passing, and both APKs assemble.

Previously on 2026-11-29: Step 3 of the daily-recommendation plan — a pure domain
interest profile. `domain/recommendation` now models interactions (opens,
recommendation opens, meaningful podcast progress), applies 7-day filtering and
3-day-half-life decay, ignores missing/zero/malformed vectors and returns
`InsufficientHistory` below three usable interactions. The normalized vector
also carries total weight and feed weights for the later ranker. No Android,
Room or AI dependencies were added. The suite has 743 JVM tests, all passing,
and both APKs assemble. D8 is recorded in `DECISIONS.md`.

Previously on 2026-11-29: Step 2 of the daily-recommendation plan — recommendation
history storage. A `recommendations` Room table (unique `articleId`, cascade to
articles, selection/delivery/open timestamps, explanation, score and skip
reason) ships in schema v10 with `MIGRATION_9_10` and an exported schema; the
small `RecommendationRepository` is wired in `AppContainer`. The plan assumed
v9, which was already used by downloads. The suite has 733 JVM tests, all
passing; debug and release APKs assemble. D4 is recorded in `DECISIONS.md`.
No scheduler, ranking or notification code was added.

Previously on 2026-11-29: Step 1 of the daily-recommendation plan — the embedding
runtime spike. LiteRT-LM moved to 0.20.0 and Kotlin to 2.4.21 (KSP unchanged);
all 727 JVM tests pass and both debug and release APKs assemble. The spike ran on the
SM-S928B with the text EmbeddingGemma 2 file and recorded load time, batch cost,
memory and cosine-similarity sanity in
`docs/decisions/2026-11-29-daily-recommendation-embedding-runtime.md`. Gate
decisions D1, D2, D5 and D9 are approved and recorded; throwaway spike code is
removed. No feature code was added.

Previously on 2026-11-29: the article list top bar now shows "Feedbil" instead
of "Artigos". It reuses the existing `app_name` string and the unused
`articles_title` resource was removed; no behavior changed. Presentation-only
change. The suite has 727 JVM tests, all passing, and the debug APK assembles.
The app was installed and launched on the SM-S928B device; visible-title and
TalkBack checks are pending with the user.

Previously on 2026-11-29: the article detail top bar now shows the feed's current
name instead of "Artigo". The name is loaded from storage in
`ArticleDetailViewModel` and falls back to the generic title on a missing or
failed lookup. The suite has 727 JVM tests, all passing, and the debug APK
assembles; device verification is pending.

Previously on 2026-11-29: enabling background sync now shows a "Bateria e
sincronização" dialog warning that OEM battery restrictions can silently stop
the periodic job. "Entendi" dismisses it; "Abrir bateria" opens the system
battery-optimisation allowlist, falling back to the app details page. The
warning appears on every activation; settings and scheduling are unchanged. A
decision file records the choice. A review added intent/fallback tests and kept
the dialog open when no settings screen can be launched. The suite has 723 JVM
tests, all passing, and the debug APK assembles.

Previously on 2026-11-28: the article list no longer has a top-bar refresh icon. A
downward swipe on the list triggers the existing refresh path through
Material3's `PullToRefreshBox`, and an "Atualizar" overflow-menu entry keeps an
accessible tap path; empty, loading and error states keep their retry buttons.
The new decision supersedes the old top-bar/no-pull-to-refresh rule. The suite
has 715 JVM tests, all passing, and the debug APK assembles.

Previously on 2026-11-28: the sync notification body now puts tag names first —
"Em x", "Em x e y", "Em x, y e z", and "Em x, y, z e mais" for more than three
tags. The old "Na tag"/"Nas tags" strings and the plural tail were replaced by
four reusable pt-BR pieces and a pure join helper with JVM tests. The suite has
712 JVM tests, all passing, and the debug sources compile.

Previously on 2026-11-28: the one-time launch refresh is now skipped when periodic
background sync is enabled. `ArticleListViewModel` checks
`BackgroundSyncSettingsStore` at its existing launch trigger; with the schedule
off, launch refresh, manual refresh and the worker are unchanged. A decision
file records the change and supersedes the unconditional launch rule, and
`LIMITATIONS.md` notes that a cold launch can show stored articles up to one
interval stale. The suite has 706 JVM tests, all passing, and the debug APK
assembles.

Previously on 2026-11-28: periodic background feed sync. The settings
row that used to say "Em breve" now opens a two-step page with a top-bar switch
(off by default), a preset interval (15 min to 7 days) and an opt-in
notification. A WorkManager periodic worker calls `FeedRefreshService` and posts
a pt-BR notification counting articles that survived retention, with up to three
feed-level tags. A dedicated decision file records that this supersedes the
"no background work" part of the Milestone 4 refresh decision for feed sync.
The suite has 709 JVM tests, all passing, and the debug sources compile.

Previously on 2026-11-28: AI model configuration. The settings page's
"Modelo de IA" row now opens `ui/settings/ModelConfigScreen`: Gemma 4 E2B stays
the only downloadable model (existing WorkManager transfer and notification
rationale), and other models are imported from a local `.litertlm` file with the
Android file picker. The active choice is persisted in SharedPreferences, the
summarizer recreates its engine when the path changes, and switching clears
cached article summaries through a DAO update. Decision recorded in
`docs/decisions/`. The suite has 674 JVM tests, all passing, and the debug APK
assembles. Earlier the same day the "Aparência" placeholder was removed and
retention moved to its own page; article content and podcast chapter titles
share `domain/HtmlEntities` for decoding.

The documentation was restructured on 2026-11-24: this file holds the cursor,
`ROADMAP.md` holds scope and milestones, `DECISIONS.md` is an index with one
file per decision under `docs/decisions/`, and open plans live in
`docs/plans/`.

## Next task

Device review of multiple daily recommendation schedules: add/remove times,
the 24-hour dialog, duplicate/too-close/limit errors, the last-schedule copy,
the plural Settings summary, TalkBack and 1.3×/2× font scaling, and two slots
delivering independent notifications. Verify the greeting follows the actual
delivery hour and that removing a time leaves at most one stale attempt that
exits without posting.

After that: cut the first tagged release — delete the old rolling release and tag
(`gh release delete latest --cleanup-tag --yes`), then `git tag v1.0.0` and
push it, and confirm the version fields (10000 / 1.0.0), the APK name and the
release notes in the Actions run. Then user verification of the relative
article-image fix and the Vantage reader refinements, then decide whether to
extend the same component language to feeds, tags, settings and podcast
surfaces. The article-resurrection follow-up is still open: a trimmed article
that the RSS feed still serves can be reinserted as a fresh row, losing read
state, podcast progress, summary, chapters, embeddings and recommendation
history. Decide the preservation strategy before implementing. No code is
committed for the date-only trim change yet; the user is testing it on device
first.

D14 is implemented and recorded. Notification grouping, in-place schedule
editing and a per-slot weekday picker remain out of scope.

## Open questions

- The rewritten prompts conflict with the active 2026-11-21 share-prompt
  decision (reading ≤3 sentences / sharing one sentence ≤15 words) and with the
  historical changelog entry. `LIMITATIONS.md` was updated to the new sharing
  wording, but the decision file and `DECISIONS.md` were left untouched pending
  approval to formally supersede that decision. Confirm the final targets
  (reading 1–2 sentences; sharing 1–2 sentences, 20–35 words) and whether the
  40-token share cap is still enough for 35 pt-BR words.
- D3 is approved and recorded: Settings-page on/off now, hour(s) later.
- The user-provided embedding-model file fallback deferred from D2 is still
  absent; if the anonymous download is unavailable, the feature stays enabled
  but ranking has no vectors and the day is skipped.
- D5 and D9 are approved — see `DECISIONS.md`: always best-effort refresh with
  no required-network constraint. D9's scheduling contract is partly superseded
  by D14: each saved time is now its own work item.
- D11/D12 are approved and recorded. D11's fixed 11:00 cut-off is partly
  superseded by D14: each slot retries every 30 minutes until 2h30 or 30 minutes
  before the next slot.
- D13 is approved and recorded: stale undelivered selections are deleted at
  startup; delivery marks before posting to protect posted rows, and skip
  reasons stay typed results and log lines, not stored rows.
- The embedding cache still embeds the newest uncached articles first, up to 10
  per run. With more than 10 new eligible articles a day, older unread articles
  may never get a vector before retention removes them. A fairer distribution was
  reviewed and deferred: it would spend the same fixed budget, could starve
  today's fresh candidates, and changes a Step 5 parameter; revisit with device
  data or a deliberate throughput decision.
- Deterministic skips (`ALL_READ`, `NO_CANDIDATES`, `BELOW_THRESHOLD`) are
  retryable, so a quiet morning can run the refresh and cache pass up to six
  times before 11:00. D11 approved that wording; narrow it only if battery or
  network testing shows a problem.
- A timezone-id change while the app is running takes effect at the next launch;
  runtime recomputation was deferred and is recorded in `LIMITATIONS.md`. Pending
  per-slot work is re-targeted then; a running attempt finishes in the old zone.
- Trade-off to revisit: a pending selection is only recoverable by its own slot
  window. A slot that failed and exhausted its retries leaves the row undelivered
  until the rolling 2h30 startup cleanup retires it and frees the article.
- Each saved schedule performs the existing best-effort refresh and up to ten
  embedding computations. Ten schedules therefore multiply network and inference
  cost; if device data shows a problem, add a "skip refresh if fetched in the
  last 30 minutes" rule later.
- Multiple schedules intentionally leave multiple notifications in the shade.
  Grouping or a summary notification is a later presentation change.
- Article resurrection after retention trim is still possible: date-only count
  trim removed the unread-first cycle, but a deleted row that the feed still
  serves is reinserted as fresh (loses read/progress/summary/chapters/embeddings/
  recommendation history). Needs a follow-up design decision.
- Search semantic quality is uncalibrated: the 0.78 cosine floor, the text
  weight and the six-related cap are provisional and need real pt-BR queries on
  a device. Text search covers titles and the feed excerpt (`description`) only.
- Search backfill runs only while the app process is alive (three batches of 20
  at launch, after refresh, and after download). If coverage lags on a large
  library, move it to a WorkManager chain; do not make the first query embed
  missing articles.
- The one-time search model prompt can be dismissed permanently; after that,
  semantic search only turns on if the embedding model is downloaded through
  daily recommendations or elsewhere. Search itself keeps working text-only.

## Pending device verification (user)

- Relative article images from the reported feed: inline images with
  root-relative `src` values should load in place, with captions and no
  duplicate hero.
- Vantage reader refinements: mint primary on actions, links, selected chips
  and unread dots; fully transparent search field with focus/keyboard/clear;
  restored 32 dp filter chips and 8 dp gaps; article-date bands, em-dash
  metadata, drawer selected state and the unframed 4 dp hero image. In article
  detail, check the AI summary panel, feed
  headings, quote rule, row-ruled tables, long pt-BR text, 1.3×/2× font scaling,
  and TalkBack.
- Article list top bar shows "Feedbil", including with TalkBack and large font
  scaling.
- Article search: the top-bar icon, field focus/keyboard, typing and clearing,
  accent-insensitive text results across feeds, system back and the top-bar back,
  opening a result and returning to the same query. Check the debounced semantic
  pass with real pt-BR queries (including conceptual queries with no exact word
  match), latency, whether the six related results are useful, the one-time model
  prompt with download/progress/cancel, text-only behavior after dismissal, and
  TalkBack/large font scaling. Search ignores the active feed/tag filter on
  purpose; confirm that feels right.
- Background sync: the battery warning on every activation ("Entendi" and
  "Abrir bateria", including TalkBack and large font scaling), enabling/disabling
  the schedule, each preset interval, Doze/battery delay, reboot, force-stop,
  notification sound/channel/tap, permission rationale and denial, and TalkBack
  on the top-bar switch and interval dialog (including large font scaling).
  Also check that launching with sync enabled shows stored articles without a
  refresh. Pull-to-refresh:
  swipe down from the top of the list, threshold/indicator feel, overlapping
  swipes while refreshing, the "Atualizar" overflow item, and TalkBack. Check
  the new notification body with 1, 2, 3 and 4+
  tags (including untagged feeds) on the device.
- Background downloads: notifications, Doze behavior, offline playback and
  TalkBack.
- Episode download icon: alignment, progress ring and TalkBack.
- Download removal confirmation dialog.
- Chapter bar hidden on episodes without chapters.
- Chapter sheet rows with long, multi-line titles, including font scaling.
- Settings page: three-dots menu entry, back, retention and model entry
  navigation with their current summaries, and TalkBack.
- Model configuration page: Gemma download/progress/cancel, notification
  rationale, local `.litertlm` import, switch confirmation, summary clearing,
  and TalkBack with font scaling.
- Retention page: back, two rows, preset dialogs, selection and the save
  snackbar, including TalkBack and font scaling.
- Daily recommendation settings: row and plural summary, on/off switch, one-time
  rationale (allow and dismiss), permission grant/denial and no re-prompt after
  denial, embedding download start, later manual permission grant, TalkBack and
  large font scaling. On an API 26–32 device, enabling must not request the
  nonexistent runtime permission. Add-time row, 24-hour dial dialog,
  duplicate/too-close/limit errors, delete action, last-schedule guard and
  editing while the feature is off.
- Daily recommendation notification: channel sound, the three localized titles,
  cold/warm/background taps, back-stack behavior, repeat tap, and TalkBack.
- Daily recommendation schedules: enabling syncs every saved time, disabling
  cancels all work, repeated app launches keep one pending work per slot, two
  times produce two independent notifications, removing a time leaves at most
  one stale attempt that exits silently, and a late-night retry can cross
  midnight with the evening greeting. Check behavior after Doze, reboot and
  force-stop. A zone-id change before the next occurrence should re-target
  pending work; a running attempt may finish in the old zone.

## Not needed for most tasks

`docs/changelog.md` (history) and `LIMITATIONS.md` (grep it by topic instead
of reading it whole).
