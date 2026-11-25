# RSS Reader MVP — Development Roadmap

## 0. Product definition

Build a local-first Android RSS reader with Kotlin and Jetpack Compose.
Keep the MVP small, readable, testable, and structured so future
features can be added without premature abstraction.

### MVP scope

- Add, edit, and remove feeds using a user-defined name and RSS URL.
- Fetch and parse RSS feeds.
- Display articles using fields provided by the feed.
- Open and read an article in the app.
- Generate an article summary locally using LiteRT, triggered by an AI
  button at the top of the article screen.
- Share an article in two ways:
  - **Share with AI:** generate a short, factual summary of the
    article and include its source URL.
  - **Normal share:** share the article title and source URL.
- Retain only articles published within the last 7 days, with a
  maximum of 100 articles per feed.
- Remember when the user last opened an article; when the 100-article
  cap is applied, unread articles are kept in preference to read ones.
- Store app data locally. No account or app-owned backend is required
  for the MVP.

### Product and UX constraints

- Simple, clean reading experience; prioritize legibility and
  accessibility.
- OLED-friendly dark theme; avoid unnecessary bright surfaces.
- Main app language: Brazilian Portuguese (`pt-BR`).
- Source code, identifiers, comments, tests, and developer
  documentation: English.
- Prepare localization infrastructure for future languages, without
  building a translation system prematurely.
- AI inference must run on-device. Do not silently send article
  content to a remote service.

### Explicitly out of scope for MVP

Do not implement unless later approved:

- User accounts, cloud sync, or remote backend.
- Full-text extraction from publisher websites.
- Recommendations, ranking, social features, or discovery beyond the
  single daily recommendation planned in §8.
- Multiple AI models or model downloads/management UI beyond what is
  necessary for the chosen MVP model. The daily recommendation adds one
  small embedding model; that is the only approved exception.
- OPML import/export (later approved as post-MVP work — see §8), folders,
  search, widgets, notifications beyond the daily recommendation in §8, or
  tablet-specific layouts.
- Complex offline media handling.

## 1. Working agreement for AI-assisted development

The AI coding agent should act as an implementation partner and Kotlin
tutor.

1. Work in small, reviewable milestones. Do not generate the entire app
   at once.
2. Before making a material technical decision, present:
   - The decision to make.
   - Viable options.
   - Main trade-offs (complexity, maintainability, performance,
     dependencies, testing, and future flexibility).
   - A recommendation, clearly marked as a recommendation rather than
     an assumed decision.
3. Wait for approval before committing to a material decision. Do not
   treat silence as approval.
4. Do not introduce libraries, architecture layers, abstractions, or
   design patterns without explaining why they are useful now.
5. Prefer idiomatic, straightforward Kotlin and Compose. Optimize for
   clarity over cleverness.
6. Explain unfamiliar Kotlin/Android concepts briefly when they appear.
   Avoid turning every change into a tutorial.
7. Keep changes focused. After each milestone, summarize files changed,
   behavior added, tests run, and remaining risks.
8. Do not silently expand MVP scope. Record proposed additions
   separately.
9. Keep all user-facing strings out of hard-coded UI code; use Android
   string resources from the beginning.
10. Never fabricate feed data, article content, model output, or test
    results.

The repository is under version control (git). Keep work in small,
reviewable commits — one milestone or sub-task per commit where
practical — so changes stay easy to review and revert.

## 2. Decision gates — resolve before implementation

The following are open decisions, not fixed technical requirements.
Discuss them with the user at the relevant milestone and record the
approved choice in `DECISIONS.md`.

| Decision | Options to discuss | Trade-offs to explain |
| --- | --- | --- |
| Minimum Android version | Choose an appropriate `minSdk` | Device reach vs API availability and maintenance |
| Project structure | Minimal single-module app vs multiple modules | Simplicity now vs isolation/build complexity |
| App architecture | Simple Compose state + ViewModel; layered architecture; other options | Learning curve, testability, coupling, future growth |
| Dependency injection | Manual construction; lightweight DI; framework | Boilerplate vs complexity and test setup |
| Local persistence | Room; another local database; simpler storage if justified | Querying/relations/migrations vs setup and maintenance |
| RSS parsing | Existing maintained parser; focused custom parser | Format compatibility and maintenance vs dependencies/control |
| Feed refresh | Manual refresh only; background refresh; both | MVP simplicity vs freshness, battery, and Android background limits |
| Network stack | Choose an HTTP client approach | Dependency size, API ergonomics, cancellation, testability |
| Article reading | Render feed-provided content; sanitized HTML; other supported format | Fidelity vs security, accessibility, and implementation effort |
| AI model/runtime | LiteRT model and supported task/runtime path | Model quality, APK/model size, latency, memory, device compatibility, licensing |
| Model delivery | Bundled model; app-managed download; other option | Offline-first behavior vs app size, storage, and update mechanism |
| AI output contract | Summary length, language, structure, and fallback behavior | Predictability vs flexibility and inference cost |
| Sharing | Android Sharesheet with plain text; other formats | Compatibility and implementation complexity |
| UI/navigation | Minimal Compose navigation approach | Simplicity vs future navigation growth |
| Theme | System-following with dark option; always-dark; other | User preference, OLED goals, and accessibility |
| Background work | No automatic work; manual refresh only; WorkManager-based background refresh | Predictability and battery vs freshness and platform constraints |
| Testing | Unit, instrumented, UI, and integration test scope | Confidence vs development time and setup |

Note: the toolchain baseline is confirmed and recorded in
`DECISIONS.md` (2026-11-18 entries): `minSdk = 26` (raised from the
template's 24 for native `java.time`), single `:app` module, AGP 9.5.1
with built-in Kotlin, `compileSdk`/`targetSdk` 37, Java 11, Gradle 9.6,
configuration cache, `kotlin.code.style=official`. Light layered
architecture (Compose UI + ViewModel + repositories) with manual
dependency construction was also approved.

Milestone 2 resolved local persistence, entity shape, duplicate
detection, the missing-date policy, and read tracking; see the
2026-11-18 entries in `DECISIONS.md`.

The daily personalized recommendation approved on 2026-11-23 has its own
decision gates; they are listed with the plan in §8. Resolve each one just
before the step that needs it, and record the outcome in `DECISIONS.md`.

Do not decide all items up front. Resolve only what is needed for the
next milestone.

## 3. Roadmap

### Milestone 1 — Project foundation

**Status:** Completed (2026-11-18). The project lived on the WSL
filesystem at inception; on 2026-11-18 it moved to `C:\feedbil` on
Windows, and the Windows-side build, unit tests, and on-device launch
were verified there. The toolchain baseline discussion concluded the
same day (`DECISIONS.md`).

**Work**

- [x] Create the Android project and verify it builds and unit tests
  pass (verified on Linux 2026-11-18, pre-move; re-verified on Windows
  2026-11-18).
- [x] Establish package naming (`com.kalogsc.feedbil`) and code style
  (`kotlin.code.style=official`).
- [x] Add a minimal Compose app shell (`MainActivity` + `FeedbilTheme`).
- [x] Add app name, launcher icon, and string resources (pt-BR). The
  default template icon was a placeholder during M1; it was replaced
  post-MVP with the Feedbil logo (see the 2026-11-19 entry in
  `DECISIONS.md`).
- [x] Establish an OLED-friendly always-dark theme (decision recorded
  in `DECISIONS.md`).
- [x] Basic project documentation: `README.md` with setup and
  build/test commands, `DECISIONS.md`, `LIMITATIONS.md`.
- [x] Initialize git and keep changes in reviewable commits.
- [x] Verify the app launches on an emulator/device (verified on a
  physical device, SM-S928B running Android 17, on 2026-11-18 on the
  Windows side).
- [x] Discuss and confirm the template-inherited toolchain baseline
  (resolved 2026-11-18; recorded in `DECISIONS.md` — `minSdk` raised
  to 26, everything else confirmed as-is).
- [x] Add a simple navigation structure only if required by the
  approved screen flow (not required; deferred to Milestones 3/4 —
  approved 2026-11-18).

**Acceptance criteria**

- App compiles and unit tests pass (verified 2026-11-18 on Linux,
  pre-move, and re-verified on Windows).
- A basic screen renders in the agreed always-dark OLED theme; launch
  verified on a physical device (SM-S928B, Android 17) on 2026-11-18.
- UI text is sourced from string resources (no hard-coded user-facing
  strings).
- Build and test commands are documented in `README.md`.
- Approved decisions are recorded in `DECISIONS.md`.

**Decision gate** — Resolve minimum Android version, project structure,
architecture approach, theme behavior, and initial dependencies.
**Resolved 2026-11-18** (see `DECISIONS.md`): theme behavior is
always-dark OLED; `minSdk = 26` with the rest of the template toolchain
confirmed as-is; single `:app` module; light layered architecture
(Compose UI + ViewModel + repositories); manual dependency
construction; no new dependencies beyond the template set.

### Milestone 2 — Domain model and local storage

**Status:** Completed (2026-11-18). Storage is implemented and covered by
JVM tests; no screen uses it yet, so the user-visible proof of
persistence arrives with Milestone 3.

**Work**

- [x] Define the minimum concepts: feed and article
  (`domain/model/Feed.kt`, `domain/model/Article.kt`).
- [x] Define stable identifiers and relationships: `Long`
  autoincrement keys; articles reference their feed and are deleted with
  it.
- [x] Store feed name, feed URL, article metadata, article content
  supplied by RSS, publication date, and feed association as
  appropriate (`data/local/entity/Entities.kt`).
- [x] Implement retention rules: remove articles older than 7 days and
  enforce a maximum of 100 retained articles per feed, keeping unread
  articles in preference to read ones.
- [x] Ensure retention runs after feed updates and when needed on app
  startup (`ArticleRepository.store`, `ArticleRepository.pruneAll`, and
  `FeedbilApplication`).
- [x] Handle missing or invalid publication dates explicitly: the stored
  date falls back to the observation time, recorded in `DECISIONS.md`.
- [x] Add a database migration strategy appropriate to the chosen
  storage: exported schemas under `app/schemas`, hand-written migrations,
  no destructive fallback.
- [x] Add read tracking (`lastReadAt`) as an approved scope addition.

**Acceptance criteria**

- Feeds and articles survive app restarts (verified by reopening a
  file-backed database in `DatabasePersistenceTest`).
- Articles are associated with the correct feed (verified in
  `ArticleStorageTest`).
- Retention is enforced per feed, not globally (verified in
  `ArticleStorageTest` and `ArticleRepositoryTest`).
- Duplicate feed entries do not create duplicate articles (verified by
  unique `(feedId, link)` and `(feedId, guid)` indexes).
- Storage behavior is covered by tests: 33 JVM tests pass on Windows
  (2026-11-18).

**Decision gate** — Resolved 2026-11-18 (`DECISIONS.md`): Room 2.8.5 with
KSP; `Long` identities and two unique indexes for duplicate detection;
publication date falling back to observation time; unread-first
retention; separate domain models; exported schemas without destructive
fallback; Robolectric-based storage tests.

### Milestone 3 — Feed management

**Status:** Completed 2026-11-19.

**Work**

- [x] Build a feed list screen.
- [x] Add a feed flow with name and URL fields.
- [x] Validate required fields and URL format.
- [x] Fetch the feed to validate that it is reachable and parseable
      before saving, or agree on another clear failure flow.
- [x] Support editing and deleting feeds.
- [x] Show loading, empty, and error states.
- [x] Avoid blocking the UI during network requests.

**Acceptance criteria**

- [x] User can add, edit, and remove feeds (verified in
      `FeedFormViewModelTest` and `FeedListViewModelTest`).
- [x] Invalid URLs and unsupported/invalid feeds produce understandable
      errors: name/URL rules in `FeedInputValidator`, HTTP status,
      not-a-feed, timeout, and network errors in `FeedFetcher`.
- [x] Network failures do not crash the app (every failure maps to a
      `FeedFetchResult`; verified in `FeedFetcherTest`).
- [x] Feed list updates after changes (the list observes Room; verified
      in `FeedListViewModelTest`).
- [x] Deleting a feed asks for confirmation because its articles are
      removed with it.
- [x] 68 JVM tests pass on Windows (2026-11-19).

**Decision gate** — Resolved 2026-11-19 (`DECISIONS.md`): rssparser for
RSS/Atom parsing, a shared OkHttp client, strict add-feed validation
(fetch and parse before saving), typed fetch errors, Navigation Compose
with string routes, cleartext `http://` feeds allowed, unique feed URLs
enforced by the storage index, and manual refresh only for the MVP.
Refresh is revised in Milestone 4: automatic once at app launch plus a
manual action, still no background work.

### Milestone 4 — Feed refresh and article list

**Status:** Completed 2026-11-19.

**Work**

- [x] Fetch and parse each saved feed through `FeedRefreshService`.
- [x] Map available RSS/Atom fields into `Article` without inventing missing
      data (`FeedArticleMapper`, `FeedDateParser`).
- [x] Handle common RSS variations and malformed entries gracefully: skip
      entries with neither guid nor link, allow guid-only entries, trim blanks
      to `null`, parse RFC 1123/822 and ISO dates, and map whole-feed failures
      to typed results.
- [x] Merge new articles with stored articles using the approved duplicate
      strategy (`OnConflictStrategy.IGNORE` in storage).
- [x] Apply 7-day and 100-article retention rules on every refresh.
- [x] Display articles in a readable combined list with title, feed name, date,
      and unread indicator.
- [x] Reflect read/unread state in the article list.
- [x] Add an explicit refresh action; also refresh automatically once on app
      launch (see the decision gate).
- [x] Define partial-failure behavior: failed feeds are listed in a dismissible
      banner with details and retry; successful feeds still update.

**Acceptance criteria**

- Refresh retrieves new entries and preserves existing retained entries
  (verified in `FeedRefreshServiceTest`).
- A failed feed does not prevent successful feeds from updating (verified in
  `FeedRefreshServiceTest`).
- Duplicate entries are not repeatedly inserted (verified in
  `FeedRefreshServiceTest` and storage tests).
- Loading, empty, partial-failure, and error states are represented in
  `ArticleListUiState` and covered by `ArticleListViewModelTest`.
- Retention limits remain true after refresh (verified in
  `FeedRefreshServiceTest`).
- The v1→v2 migration preserves data and adds a nullable fetch time (verified
  in `DatabaseMigrationTest`).
- 102 JVM tests pass on Windows (2026-11-19).

**Decision gate** — Resolved 2026-11-19 (`DECISIONS.md`): articles-first home
with feed management behind a top-bar action; automatic refresh once per app
process at launch plus a manual refresh action (no timer, no background work);
persisted `lastFetchedAt` with a hand-written v1→v2 migration; initial articles
stored when a feed is added or its URL changes; bounded concurrency of four,
no automatic retries; dismissible partial-failure banner; pt-BR absolute
short dates in the list. The M3 "manual refresh only for the MVP" decision is
superseded in part by the launch refresh.

### Milestone 5 — Article reading experience

**Status:** Completed 2026-11-19.

**Work**

- [x] Build an article detail screen with title, metadata, content and a
      "Conteúdo fornecido pelo feed" caption.
- [x] Display only content available from the RSS feed for the MVP,
      preferring `contentHtml` over `description`.
- [x] Render common HTML formatting, safe links and inline `<img>` images
      through a pure-Kotlin sanitizer plus Compose and Coil.
- [x] Make long text comfortable to read: capped line length, `sp` typography,
      spacing, vertical scrolling and OLED dark contrast.
- [x] Handle absent descriptions/content and malformed markup without
      crashing; drop scripts, styles, iframes and unsafe URL schemes.
- [x] Record when an article is opened so the list can reflect read state.
- [x] Provide a back arrow and normal system back to return to the list.

**Acceptance criteria**

- [x] Article content is readable on small screens and with larger system
      font settings (scalable `sp` typography, no fixed text height).
- [x] Malformed or absent content does not crash the screen.
- [x] External links open in the external browser after `http(s)` validation;
      unsafe URLs become plain text.
- [x] The "Conteúdo fornecido pelo feed" caption and "Abrir original" action
      distinguish RSS content from the publisher's full article.
- [x] 124 JVM tests pass on Windows (2026-11-19), including the review
      follow-up regression cases.

**Decision gate** — Resolved 2026-11-19 (`DECISIONS.md`): Compose +
sanitized rich text with Coil images; images loaded on demand from inline
`<img src>` only (no local image storage, no schema change); external browser
for all links; images are a required feature and are no longer stripped.
`RssItem.image`/enclosure images and offline image storage remain deferred.

### Milestone 6 — On-device AI summary

**Status:** Completed (2026-11-19). Review fixes were applied the same day.
All 157 JVM tests pass and debug/release APKs assemble. On-device inference
with the real 2.59 GB model was verified on a physical device during milestone
8, with all checks passing.

**Work**

- [x] Select and validate a LiteRT-compatible model suitable for short
  article summaries (Gemma 4 E2B IT int4, ~2.59 GB, Apache-2.0, public).
- [x] Confirm model license, redistribution terms, supported Android
  devices, memory requirements, and model size (see `DECISIONS.md` and
  `LIMITATIONS.md`; runtime v0.16.1 documents the model).
- [x] Implement a small AI interface (`ArticleSummarizer`) so UI code does
  not depend directly on runtime details.
- [x] Add the top-of-article AI button.
- [x] Run inference locally using the article content available in the app.
- [x] Show progress, generated summary, and understandable error states.
- [x] Handle empty/short content, overly long input, inference failure, and
  unavailable model.
- [x] Keep inference off the main thread (background dispatcher + mutex).
- [x] Do not transmit article text to a remote service. The only network
  request is the one-time model file download.

**Acceptance criteria**

- [x] Summary generation is fully offline once the model file is available
  (code path verified by unit tests and confirmed on a physical device).
- [x] UI remains responsive during inference (native work off the main
  thread; modeled in ViewModel tests).
- [x] Failure does not block normal reading (covered by tests).
- [x] Output is presented as generated content, not as verified fact
  ("Resumo gerado por IA" label; prompt forbids fabrication).
- [x] Model/runtime behavior and device requirements are documented.
- [x] 157 JVM tests pass on Windows (2026-11-19).

**Decision gate** — Resolved 2026-11-19 (`DECISIONS.md`): LiteRT-LM Kotlin API
pinned to 0.16.1 for Kotlin 2.2 compatibility; fixed public Gemma 4 E2B model
with anonymous in-app download into `filesDir` and size validation; CPU
backend; entire article text as input with no truncation for now; pt-BR output
of ~2–3 sentences; untrusted article text may not issue instructions. A model
picker is deferred, and summary reuse is left for Milestone 7.

### Milestone 7 — Sharing

**Status:** Completed (2026-11-19). All 178 JVM tests pass and both debug
and release APKs assemble. Real share targets and on-device inference were
verified on a physical device during milestone 8.

**Work**

- [x] Add a share action at the top of the article screen.
- [x] Present two explicit actions:
  1. **Share with AI:** reuse a generated summary or generate one on
     device, then append the original source URL.
  2. **Normal share:** share the article title and original source URL.
- [x] Use the Android sharing mechanism agreed for the MVP (plain
  `ACTION_SEND` and the system chooser).
- [x] Define behavior when AI is unavailable or generation fails: a
  dismissible dialog offers normal share and, when relevant, model download.
- [x] Include the validated source URL in both share texts and keep the
  "Resumo gerado por IA" label on the article screen. The shared AI text
  deliberately has no label (approved override — see `DECISIONS.md`).

**Acceptance criteria**

- [x] Both share options produce plain text for the system chooser and use
  common Android share targets (share text and ViewModel share events are
  covered by JVM tests; the chooser/intent path itself has no device or UI
  test).
- [x] Normal share does not invoke AI (verified in
  `ArticleShareViewModelTest`).
- [x] AI share includes a short summary and source URL, reusing an existing
  summary or generating one on demand (verified in
  `ArticleShareViewModelTest`).
- [x] AI failure provides a useful fallback without losing the article
  (verified in `ArticleShareViewModelTest`).
- [x] No share action sends content to a remote AI service: AI sharing
  reuses the M6 on-device inference path.
- [x] 178 JVM tests pass on Windows (2026-11-19).

**Decision gate** — Resolved 2026-11-19 (`DECISIONS.md`): plain
`ACTION_SEND` + `Intent.createChooser()` with `text/plain`; a top-bar share
icon with a two-item dropdown; in-memory summary reuse with on-demand
generation when needed; a clear fallback dialog offering normal share and
never an automatic model download; normal text of `title` then `url`, AI text
of `summary` then a blank line then `url`, with no generated-content marker
in the shared text as an explicit override.

### Milestone 8 — Quality, accessibility, and MVP hardening

**Status:** Completed (2026-11-19). All automated checks pass (196 JVM tests,
debug and release APKs assemble), and the manual device checks listed below
were run by the user on a physical device with all checks passing. The M8
decisions and their rationale are in `DECISIONS.md`.

**Work**

- [x] Review navigation, loading, empty, error, and offline states. The audit
      found no offline state by design; typed network errors and the
      partial-failure banner are the approved approach.
- [x] Verify dark theme and OLED-friendly surfaces in code (`Color.kt`,
      `Theme.kt`, `themes.xml`): true-black background/surface, no dynamic
      color, no light theme. Visual confirmation on a device passed.
- [x] Check contrast, touch target sizes, screen reader labels, focus
      order, and font scaling. Static audit found ≥48dp targets, `sp` text
      with no fixed text heights, and no color-only meaning. Concrete gaps
      (unnamed loaders, refresh state, read/unread state, share-menu state,
      feed-row role) were fixed and covered by new Robolectric Compose tests.
      TalkBack traversal and 200% font scaling were confirmed on a device.
- [x] Test on a physical device — the user's manual checks all passed
      (2026-11-19); no emulator check was performed.
- [x] Test feeds with different RSS formats, missing fields, malformed
      content, duplicate entries, and stale articles with deterministic
      fixtures (`FeedParsingTest`, `FeedArticleMapperTest`, storage and
      refresh tests). Live third-party feeds were also checked manually on a
      device (2026-11-19).
- [x] Test airplane mode and network interruptions — passed on a physical
      device (user, 2026-11-19).
- [x] Check database migrations and retention edge cases: `DatabaseMigrationTest`,
      `ArticleStorageTest`, `ArticleRepositoryTest`, and `FeedRefreshServiceTest`
      cover v1→v2, the 7-day cutoff, the unread-first 100-article cap, and
      retention after restart/refresh.
- [x] Review app permissions: only `INTERNET` is declared and is required.
      Android Auto Backup was disabled so local data never leaves the device.
- [x] Check startup, refresh, scrolling, and AI inference responsiveness —
      passed on a physical device (user, 2026-11-19).
- [x] Document known limitations in `LIMITATIONS.md`, including the backup
      change and offline behavior.

**Acceptance criteria**

- [x] Core flows work without network access after data/model availability,
      except feed refresh — satisfied by storage-backed reading and
      on-device inference; airplane-mode behavior confirmed on a device.
- [x] No known crash in core flows — no crash found in automated tests or
      reported from manual device checks.
- [x] Accessibility basics are checked — static audit, 17 new Compose
      semantics tests, and TalkBack traversal on a device.
- [x] Retention behavior is verified with automated tests.
- [x] MVP limitations and device requirements are documented.

**Decision gate** — Resolved 2026-11-19 (`DECISIONS.md`): disable app backup
so feeds/articles stay local, rely on typed network errors instead of a new
connectivity permission/state, verify accessibility with fixes plus
Robolectric Compose tests, and delegate manual device checks to the user.

## 4. Suggested screen map

Keep the initial navigation small:

- **Feeds / Articles:** list of feeds and/or a combined article list.
  Decide whether the home screen is feed-first or all-articles-first.
- **Add/Edit Feed:** name and URL form.
- **Article Detail:** feed-provided article content; AI summary
  action; share action.
- **Share choices:** two actions, AI and normal. Prefer a simple
  native or Compose choice surface appropriate to the chosen
  interaction.

Do not add separate screens unless the interaction requires them.

The daily personalized recommendation adds no screen: the notification is its
user experience. If decision D3 approves explicit enablement, it is one entry
in the existing article-list three-dots menu, not a new navigation destination.

## 5. Core data and behavior requirements

These are product requirements, not prescribed implementation details.

### Feed

- User-provided name.
- RSS URL.
- Stable local identity.
- Optional metadata only when useful and available.

### Article

- Stable local identity.
- Associated feed.
- Original article URL.
- Available title, description/content, publication date, and other
  useful RSS fields.
- Read state: when the user last opened the article.
- No assumption that every feed provides every field.

### Retention

- Maximum age: 7 days.
- Maximum count: 100 articles per feed.
- Enforce both rules consistently.
- When a publication date is absent or unparseable, the observation
  time is used.
- Unread articles are kept in preference to read ones within the
  count limit.
- Treat retention as a storage rule, not just a UI filter.

### AI

- All inference runs on-device.
- Use only content stored from the RSS feed.
- AI summary and AI share are distinct user actions, even if
  implementation can reuse a previously generated summary.
- Preserve the original source URL in AI share output.
- Handle model unavailability and inference errors without breaking
  reading or normal sharing.

## 6. Testing strategy

Add tests alongside each feature rather than postponing all tests until
the end.

- **Unit tests:** retention policy, duplicate detection, RSS-to-domain
  mapping, validation, AI input preparation, share text formatting,
  recommendation signal weights/decay, cold-start fallback, candidate
  eligibility, ranking/threshold, prompt bounds, notification text, and
  next-run scheduling calculations.
- **Persistence tests:** feed/article writes, relations, deletion
  behavior, migrations, retention queries, recommendation history and
  deduplication, and embedding-cache invalidation.
- **Integration tests:** feed fetching and parsing using local fixture
  files or controlled test responses; daily recommendation orchestration
  with fake embedders/LLM/time and no live model.
- **Compose/UI tests:** add feed, display articles, open article, AI
  loading/error/success states, share choices, and notification-tap
  navigation where the JVM/Robolectric setup allows.
- **Device checks:** offline behavior, font scaling, TalkBack basics,
  dark theme, AI memory/performance.

Avoid tests that depend on live third-party feeds for deterministic CI.

## 7. Repository documentation

Keep documentation short and current:

- `README.md` — project purpose, setup, build/test commands, MVP
  scope.
- `AGENTS.md` — working agreement for AI-assisted development (agent
  instructions); keep separate from `README.md`.
- `ROADMAP.md` — this roadmap; update status as milestones complete.
- `DECISIONS.md` — approved decisions, date, alternatives
  considered, rationale. Includes a clearly marked pending-discussion
  section for decisions inherited from the project template.
- `LIMITATIONS.md` — known MVP limitations and device/model
  requirements.

Do not create documentation files that duplicate one another.

## 8. Definition of MVP complete

The MVP is complete when a user can:

1. Add an RSS feed using a name and URL.
2. Refresh feeds and see available articles.
3. Read the content provided by the RSS feed.
4. Generate an article summary locally with LiteRT.
5. Share either a concise AI summary plus source URL, or title plus
   source URL.
6. Restart the app and retain local feeds and articles.
7. Use the app with readable dark mode and basic accessibility support.
8. Rely on the 7-day / 100-articles-per-feed retention rule.

Everything else should be treated as a post-MVP proposal.

**Status:** All eight criteria were met by 2026-11-19. The final manual device
checks were run by the user and all passed; see the milestone 8 section above.

### Post-MVP — launcher icon (2026-11-19)

The template placeholder icon was replaced with the Feedbil logo (solid
`#131313` background, white "f + RSS" mark in the adaptive safe zone). No
app behavior changed; launcher and splash-screen appearance still needs a
device check by the user. Rationale and alternatives: `DECISIONS.md`.

### Post-MVP — release build crash fix (2026-11-20)

The signed release APK crashed on launch with an `IllegalAccessError` in
Kotlin's multifile part-class hierarchy after R8 repackaging; the debug
install was unaffected. A targeted keep rule was added in
`app/src/main/keepRules/rules.keep`. `assembleRelease` succeeds, the R8
mapping no longer repackages those classes, and all 196 JVM tests pass.
Launch verification with the next signed CI release APK on a physical
device is pending. Decision and alternatives: `DECISIONS.md`.

### Post-MVP — two-step add-feed flow (2026-11-20)

Adding a feed now asks for the URL first on a dedicated page ("Qual a url do
feed?"), verifies it, then asks for an editable name prefilled from the feed's
`<title>`. Verification errors stay on the URL page under the input. The name
page shows "Adicionar feed" and can return to the URL page. Editing a feed is
unchanged. The verification result is reused at save time, so no extra request
is made. `FeedFetchResult.Success` now carries the optional channel title.
All 218 JVM tests pass; the debug APK assembles. Manual device verification of
the new layout and keyboard/back behavior is pending. Decision and
alternatives: `DECISIONS.md`.

### Post-MVP — cached AI summaries (2026-11-21)

Generated summaries are now cached on the article row in Room (schema v3).
Reopening an article loads the cached text without inference; with no cache
the screen offers generation when the model is ready or a download action when
it is not. The later sparkles-icon change removed regeneration and made stored
text start hidden — see the post-MVP entry below. All 233 JVM tests
pass and the debug APK assembles. Manual device verification of reopening an
article after leaving the screen and after an app restart is pending. Decision,
superseded choice, and alternatives: `DECISIONS.md`; cache limits:
`LIMITATIONS.md`.

### Post-MVP — streamed AI summaries (2026-11-21)

The summary is now revealed as the model writes it. The LiteRT token stream is
exposed as a cold `Flow<SummaryResult>` that emits `InProgress` text; the article
screen shows a growing draft and switches to the finished text when generation
completes. Only the final text is cached or shared. All 244 JVM tests pass and
both debug and release APKs assemble. Manual device verification of the reading
cadence and TalkBack behavior is pending. Decision and alternatives:
`DECISIONS.md`.

### Post-MVP — HTML tables and richer article content (2026-11-21)

The article renderer now shows real tables instead of collapsing every cell
into one paragraph. `ArticleContentFormatter` emits `Heading`, `ListItem`,
`Quote` and `Table` blocks alongside paragraphs and images; tables carry a
caption, header cells and inline formatting. Compose renders aligned rows and
columns (wrapping text, horizontal scroll for wide tables) with accessible cell
descriptions, and gives headings, lists and blockquotes distinct styling.
`SummaryInputBuilder` uses a shared `plainText()` helper so text from the new
blocks still reaches on-device summaries.

`colspan`/`rowspan` and nested tables are not supported in this first version;
they are documented in `LIMITATIONS.md`. A review pass also fixed structured
markup such as `<blockquote><p>…</p></blockquote>` (block type is now preserved
through nested block tags), header-row misclassification after `</thead>`,
caption/table boundary handling, extra blank lines in AI input from images, and
added deterministic caps on table rows and columns. A follow-up made all cells
in a row share the tallest cell's height instead of sizing independently. All
265 JVM tests pass and both debug and release APKs assemble. Manual device
verification of the table layout and TalkBack descriptions is pending. Decision
and alternatives: `DECISIONS.md`.

### Post-MVP — consistent green accent (2026-11-21)

The feed-list floating action button and the add-feed arrow were purple because
`primaryContainer`/`onPrimaryContainer` were unset in the dark color scheme and
fell back to Material 3 defaults. Every color role used by the app's components
is now set explicitly from the palette in `Color.kt`, with `FeedbilColorScheme`
in `Theme.kt` as the single source of truth. No screen code changed: the buttons
already read those roles, and future configuration can swap the scheme in one
place. A tonal-green container shade was tried first, but the FAB still looked
different from filled buttons, so the container roles now alias the primary
pair and all accent surfaces share one tone. Manual device verification of the
final colors is pending. Decision and alternatives: `DECISIONS.md`.

### Post-MVP — sparkles icon is the only summary action (2026-11-21)

The article metadata area is now a row: "Publicado em …" and "Por …" stay
stacked on the left, with a right-aligned, icon-only sparkles button. A cached
summary starts hidden and the icon toggles its visibility; the separate
generate/"Tentar novamente" button is gone, and stored summaries are never
regenerated because the fixed model would return the same text. With no
summary, the icon generates when the model is ready, or opens a popup offering
"Baixar modelo" and "Cancelar" when it is not; during download the popup shows
progress and a Cancel action that aborts it. The summary card now contains only
the label, text (including the streaming draft) and inline status/errors, and is
omitted when empty. All 276 JVM tests pass and both debug and release APKs
assemble. Manual device verification of the icon alignment, popup layout and
TalkBack behavior is pending. Decision, superseded choice and alternatives:
`DECISIONS.md`.

### Post-MVP — loading icon replaces summary status text (2026-11-21)

During generation the summary icon now becomes a small loading indicator and
the button stays disabled. The "Gerando resumo…" text and spinner were removed
from the summary card, which is omitted until draft text or an error exists.
`ai_summary_generating` was replaced by `ai_summary_loading`, used only as the
icon's accessible name so the loading state stays exposed to TalkBack. No
generation, cache or sharing behavior changed. Decision and alternatives:
`DECISIONS.md`. Manual device verification of the spinner and TalkBack is
pending.

### Post-MVP — shorter AI-share summary with a streaming preview (2026-11-21)

There are now two on-device prompts: the reading summary keeps its ≤3-sentence
instruction and 200-token cap, while a new sharing prompt asks for one direct
sentence of at most 15 words with a 40-token cap. `SummaryInput.maxOutputTokens`
carries the cap into LiteRT. AI sharing generates its own short summary instead
of reusing the cached reading summary; that text lives only in the article
screen's memory, so no schema or migration changed.

The "Compartilhar com resumo de IA" dropdown item now has a right-aligned
sparkles icon that becomes a loading indicator while generation starts. The
first streamed token opens a read-only preview popup showing the exact text to
be sent (short summary, blank line, source URL); the "Compartilhar" button stays
disabled until generation finishes, and "Cancelar" aborts it. Normal sharing is
unchanged and still opens the chooser immediately. A failed share generation
closes the preview and offers the existing fallback dialog.

All 293 JVM tests pass and both debug and release APKs assemble. Manual device
verification of the menu icon, streaming cadence, popup layout and TalkBack
behavior is pending. Decision, superseded choices and alternatives:
`DECISIONS.md`; new limitation: `LIMITATIONS.md`.

### Post-MVP — group articles by date in the list (2026-11-21)

The combined article list is now split into day sections in the style of a
Nubank card list: a sticky header ("Hoje", "Ontem", or a weekday name such as
"Segunda") sits above a rounded card containing that day's articles. Grouping
is derived in the UI by a pure `groupArticlesByDate` helper from the already
date-ordered repository flow, so no ViewModel, Room, or schema change was
needed. Rows keep their full date in the subtitle. Future-dated articles are
clamped to "Hoje" so a misconfigured feed cannot produce a stray weekday
header. Row titles use a tighter 20.sp line height and a 4.dp gap above the
subtitle, both set locally in `ArticleRow` so the article reader's typography
is unchanged. All 286 JVM tests pass and the debug APK assembles. Manual
device verification of the sticky header and card appearance is pending.
Decision and alternatives: `DECISIONS.md`.

### Post-MVP — podcast playback (approved, planned 2026-11-21)

The user asked for a simple podcast player with play/pause, `psc:chapters`
support, and clickable `00:03:35`-style timestamps in article content. The
decision is recorded in `DECISIONS.md` (2026-11-21). Work is split into small
milestones so the app stays buildable after each step:

1. **Storage foundation:** schema v4 (`chapters` and `playback_positions`
   tables), migration and exported schema, domain models, mappers, DAO and
   repository methods, with JVM tests.
2. **Chapter extraction:** raw-feed parsing for psc chapters, description
   timestamp regex, Podcast Index JSON fallback, precedence/merge rules, and
   `FeedFetcher` reworked to fetch the XML once. Deterministic fixture tests.
3. **Playback engine:** Media3 ExoPlayer in a foreground `MediaSessionService`,
   manifest permissions and notification channel, MediaController wiring.
4. **Player UI:** article-screen play/pause, progress, tappable chapter list,
   saved-position restore and writes, pt-BR strings and Compose tests.
5. **Hardening:** accessibility, documentation (`LIMITATIONS.md`), manual
   device verification of streaming, notification controls, and position
   restore by the user.

**Post-MVP — player refinements from device testing (2026-11-21):** Removed the
"Continuar de onde parou" chip in favour of silent resume on play; the player now
prepares the episode when the article opens, showing a labelled loading spinner
until the real duration/position arrive; the progress bar is a scrubbable slider
that seeks once on release; finishing an episode clears its saved position. The
idle media notification stays hidden until playback starts. Verified by JVM
tests; awaiting the user's second device review.

**Post-MVP — player affordances (2026-11-21):** Inline chapter timestamps are
now styled with the primary colour and an underline so they read as tappable;
the progress slider now always shows the original thin
`LinearProgressIndicator` split with no visible thumb; a temporary grow-on-press
variant was tried and removed after device testing as unnecessary. Dragging to
seek is unchanged. Awaiting the user's device review; no commit yet.

**Post-MVP — reopening a loaded episode (2026-11-22):** Opening a podcast
article whose episode is already loaded in the shared player now adopts its
live state instead of preparing it again. Covered by JVM ViewModel tests;
awaiting the user's device check.

**Status:** Steps 1–4 completed 2026-11-21. Step 1 added schema v4
(`chapters` and `playback_positions`); step 2 added one-fetch parsing and
psc/description/Podcast Index chapter extraction; step 3 added the audio URL
(schema v5), Media3 1.11.1 with a foreground service, permissions, notification
channel and a lazy `PlaybackController`; step 4 added the bottom mini-player,
clickable chapter rows, inline timestamp seeks gated on `audioUrl != null`,
silent resume on play (no chip), and position persistence on pause/seek/end/
`ON_STOP`/30-second throttle. Storage, mapping, ViewModel actions, formatter
annotations, and Compose semantics are covered by JVM tests; real streaming,
notification controls and TalkBack still need a device check. Step 5
(hardening and documentation) remains.

### Post-MVP — selectable article text (2026-11-22)

The article screen's content column is now wrapped in a single
`SelectionContainer`, so the title, the AI summary (including the streaming
draft) and every feed text block share one selection scope. Long-press starts a
selection and the platform toolbar provides copy/share actions; "Select all"
copies the whole article. Compose Foundation does not auto-scroll a static-text
selection, so a single drag is limited to the visible viewport. No new
dependency, string resource, data model or schema change was needed; no
`DECISIONS.md` entry is required because this follows the already-approved
Compose text renderer. All 344 JVM tests pass and the debug APK assembles.
Manual verification of long-press/copy, link and podcast-timestamp taps,
scrolling, and TalkBack is pending on a device. No commit yet.

### Post-MVP — ignore HTML comments in article content (2026-11-22)

`<!-- ... -->` markers in feed HTML are now removed by
`ArticleContentFormatter` from the full raw HTML before the 200,000-character
cap and before any tag parsing, instead of being rendered as plain text. Doing
it up front means tag-like text, a `>`, a fake closing tag for `<script>` or a
comment crossing the cap cannot leak into the reader or inject fake blocks
(including table cells). The reader and the on-device summary input now share
this one path: a linear `stripComments` scan in the formatter replaced the
regex that previously protected only summaries, and the duplicate in
`SummaryInputBuilder` was removed. The scan is linear on purpose — a lazy
DOTALL regex backtracks quadratically when a feed contains many unterminated
markers, which would block the UI thread. An unterminated comment keeps the
rest of the article instead of hiding it, per the existing malformed-markup
policy (see `LIMITATIONS.md`). A review pass also updated the formatter's KDoc
and added regressions for comments inside skipped tags, comments crossing the
cap, comment markers in attributes and many unterminated markers. All 356 JVM
tests pass and the debug APK assembles. Manual device verification of the
rendered article is pending. No new `DECISIONS.md` entry: this fixes the
already-approved sanitized-rich-text approach rather than introducing a new
decision. No commit yet.

### Post-MVP — navigation menu in the article list top bar (2026-11-22)

The "Feeds" button in the article list top bar was replaced by a vertical
three-dot button that opens a dropdown menu with the "Feeds" page action. It
follows the existing share-menu pattern, including expanded/collapsed state for
TalkBack, and keeps the `onOpenFeeds` callback unchanged, so navigation and all
other screens are untouched. This makes room for future entries such as a
settings page. New pt-BR string resources cover the button and its state
labels; no new dependency, view model, or route was added. All 357 JVM tests
pass and the debug APK assembles. Manual device verification of the menu and
TalkBack is pending. No `DECISIONS.md` entry: this is a UI presentation change
using the already-approved dropdown pattern. No commit yet.

### Post-MVP — filter articles by feed (2026-11-22)

The article list now has a hamburger icon before "Artigos" that opens a
modal drawer sliding in from the left. It lists "Todos os artigos" first,
then every saved feed with its unread count on the right; edge swipe,
system back and tapping the scrim outside close it. The sheet is 80% of
the screen width (overriding Material 3's default 360 dp cap), the
selected item only turns its text primary (no filled indicator), and the
list starts at the app-bar height, aligned with the article list. Selecting a feed narrows the list to that feed;
while a filter is active, a banner below the top bar shows "Filtrando por
<feed>" with a "Mostrar todos" action, styled like the refresh-failure
banner and placed above it. A feed with no retained articles gets its own
empty state with the same action. The filter is session-only and is
cleared automatically if its feed is deleted.

Filtering is expressed as a small `ArticleFilter` sealed interface in
`domain/model` (`All`, `ByFeed`) whose variants own a `matches` predicate;
the ViewModel keeps the unfiltered list and derives the visible one through
a single helper, so adding a tags criterion later needs only a new variant
and its picker. No storage, DAO, or schema change was needed. The three-dot
"Feeds" menu stays as it was. All 385 JVM tests pass and the debug APK
assembles. Manual device verification of the drawer gesture, banner, and
TalkBack is pending. Decision and alternatives: `DECISIONS.md`.

### Post-MVP — tags and tag filtering (2026-11-22)

Tags are global labels with a name and a randomly assigned colour from a fixed
palette (excluding black and the primary mint). Adding or editing a feed now
shows a tag picker below the URL and name fields: a live-search input with an
add button and pill chips (colour dot, border, primary fill when selected).
Creating a tag
that already exists — ignoring case — selects the existing one instead.
Assignments are stored in Room schema v6 (`tags` and `feed_tags`), so they
survive restarts and cascades with feed deletion.

The article list has a filter icon to the right of refresh — refresh is kept —
that toggles an accordion of tag chips below the top bar. Selecting several tags
combines them with AND; the first tag press cancels a feed filter, and selecting
a feed in the drawer clears the tag selection. The tag filter, its selection,
and the accordion state are session-only, like the feed filter. A banner shows
the active tag count and a tag-specific empty state is shown when nothing
matches. All 444 JVM tests pass and both debug and release APKs assemble;
manual device verification of the picker, accordion, chip layout and TalkBack
is pending. Decisions, alternatives, and limitations: `DECISIONS.md`,
`LIMITATIONS.md`.

### Post-MVP — unread chip in the tag filter (2026-11-22)

The tag accordion now starts with a fixed "Não vistos" chip (white dot, primary
fill when active) that narrows the list to articles the user has never opened.
It is the only criterion that combines with a per-feed filter: "Não vistos" can
be paired with one feed or with any number of tags, while ordinary tags remain
mutually exclusive with feeds. "Todos os artigos" and "Mostrar todos" clear
everything. Each supported combination has its own banner label and empty state,
and the chip remains visible even when no tags exist.

`ArticleFilter` was refactored from sealed variants into one value object with
independent `feedId`, `tagIds` and `unreadOnly` criteria combined with AND. The
UI derives chip and drawer selection from that filter, and a domain guard keeps
the invalid feed+tags combination out of the model. Domain, ViewModel (including
the "mark read → disappears" re-emission case), and Compose semantics tests were
added. Decisions and alternatives: `DECISIONS.md`.

### Post-MVP — feed form field order (2026-11-23)

The add and edit forms now follow URL → Name → Tags. The two-step add flow
is unchanged: the URL stays on its first page, while the name field moved
above the tag picker on the second page. The edit screen keeps all three
fields on one page and was reordered from Tags → Name → URL to URL → Name →
Tags; Save remains last in both forms. Compose bounds assertions cover the
new order. All 446 JVM tests pass and the debug APK assembles. Manual device
verification of the layout and keyboard flow is pending. No `DECISIONS.md`
entry: this is a presentation change that keeps the approved two-step flow.
No commit yet.

### Post-MVP — tag management pages (2026-11-22)

The three-dots menu in the article list now has a "Tags" item under "Feeds".
The new tags page reuses the feed form's search/add row, lists every tag with
its colour dot, opens a confirmation dialog before the X deletes a tag, and
navigates to an edit page on row tap. The edit page can rename a tag and open a
popup with a checkbox per feed to attach or unattach the tag; toggles are saved
immediately. Its original HSV colour picker (preview + hex value) has since
been removed — see the next entry. `TagRepository` gained typed rename results,
delete, and tag-centric feed assignment methods; Room schema v6 already had the
needed tables, so no migration was added. The article list drops a selected tag
from its session filter when that tag is deleted. All 481 JVM tests passed at
the time and the debug APK assembled. Manual device verification of the new
pages and TalkBack is pending. Decision and alternatives: `DECISIONS.md`;
updated constraints: `LIMITATIONS.md`.

### Post-MVP — tag edit: no colour picker, attach row before Save (2026-11-22)

The tag edit page no longer exposes colour controls: the HSV sliders, preview
and hex text are gone. A tag keeps the random palette colour it received at
creation. `TagRepository.update(id, name)` is now rename-only and reuses the
stored colour, so no UI can change it; the unreachable `INVALID_COLOR` result,
the HSV conversion helpers and the unused colour strings were removed with
their tests. "Anexar a feeds" now sits above "Salvar". All 477 JVM tests pass
and the debug APK assembles. Decision and alternatives: `DECISIONS.md`;
constraints: `LIMITATIONS.md`.

### Post-MVP — animated tag-filter accordion (2026-11-23)

The tag-filter panel now expands and collapses with a short vertical slide and
fade instead of appearing instantly. `AnimatedVisibility` with
`expandVertically`/`shrinkVertically` plus `fadeIn`/`fadeOut` (a 200 ms tween)
replaces the previous `if (tagsExpanded)` in `ArticleListScreen`; the panel's
content, the toggle button's `stateDescription`, ViewModel state and strings
are unchanged. No new dependency is needed — Compose Animation arrives
transitively with Material 3. This is a presentation change, so no
`DECISIONS.md` entry. Compose Animation does not honour the system "reduce
motion" setting automatically; that is intentionally out of scope here.
Manual device verification of the expand/collapse feel is pending.

### Post-MVP — navigation menu icons and right-edge alignment (2026-11-22)

The article-list three-dots menu now shows a leading RSS icon on "Feeds" and a
tag icon on "Tags". Both are small local vector drawables with no content
description, so TalkBack still announces only the item labels. The popup is at
least 220.dp wide (Material 3 still caps items at 280.dp) and now ends flush
with the screen edge: instead of hard-coding a top-app-bar padding, the menu
offset is derived from the measured position of the Box that anchors the popup,
which also handles insets and RTL. `ArticleListScreenA11yTest` covers the width
and the offset calculation. All 479 JVM tests pass and the debug APK assembles. Manual
device verification of the icon layout and alignment is pending. No
`DECISIONS.md` entry: this is a presentation change using the existing
dropdown pattern.

### Post-MVP — feed image hero in the article detail (2026-11-23)

Articles now store one validated, feed-provided `imageUrl` (schema v8 with a
hand-written migration) and render it as a hero after the title/metadata row
and before the AI summary. The mapping uses rssparser's per-item image field,
which covers item-level `itunes:image`, `media:thumbnail`, image enclosures
and the first inline image; channel-level show art is deliberately not used.
A refresh updates the image of articles that already exist, and the first
inline image block matching the hero is suppressed to avoid a duplicate.

Deterministic parser fixtures cover the XML forms, and mapper, storage,
migration, formatter and Compose semantics tests cover the rest. All 503 JVM
tests pass; manual device verification of the hero layout is pending. Decision
and alternatives: `DECISIONS.md`; known limits: `LIMITATIONS.md`.

### Post-MVP — daily personalized article recommendation (approved, planned 2026-11-23)

**Status:** Planned 2026-11-23; no code started. Step 1 (embedding spike) is
blocked on decisions D1/D2. Baseline at planning time: 503 JVM tests passing.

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

#### Findings from the existing project (2026-11-23 audit)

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
- **Background work:** no WorkManager or other background scheduler exists.
  Feed refresh is launch-once plus manual (Milestone 4). The only notification
  code is Media3's media notification. `POST_NOTIFICATIONS` is not declared
  or requested. Navigation uses plain string routes in `FeedbilNavHost`; the
  article detail route already takes an `articleId`.
- **Architecture:** single `:app` module, manual construction in
  `AppContainer`, UI → ViewModel → repository, with small pure domain helpers
  for testable rules. Keep this shape: no new module or DI framework.
- **Retention:** 7 days and 100 articles per feed, unread-first. A candidate
  pool must respect retention, and recommendation/embedding rows must
  disappear with their article.

#### Decision gates for this feature

Resolve each gate with the user before the step that needs it, and record the
approved choice in `DECISIONS.md`. Recommendations below are proposals, not
decisions.

| Gate | Needed before | Options | Recommendation |
| --- | --- | --- | --- |
| **D1 — Embedding runtime** | Step 1 | (a) Upgrade LiteRT-LM to a release with an embedding API, which likely requires a Kotlin/AGP upgrade and re-verifying the rssparser, Coil, and summary pins. (b) Use a separate maintained on-device embedding path (for example MediaPipe/TFLite) with EmbeddingGemma and its tokenizer. (c) Defer embeddings: derive topics with the existing LLM and rank lexically. | Prove (a) with a time-boxed spike. If the toolchain cascade is too large, evaluate (b) before accepting (c). Do not merge feature code until the spike builds and runs on a device. |
| **D2 — Embedding model and delivery** | Step 1 | Text-only EmbeddingGemma 2 270M (~165 MB, 768-dim) vs multimodal 740M (~485 MB); bundle vs anonymous on-demand download. | Use the text-only model: feed content is text. Deliver it with the existing anonymous-download pattern, after explicit enablement, with the same `.part` + size validation rules. Record the URL, byte count, license, and output dimension. |
| **D3 — Enablement and notification permission** | Step 9 | (a) Default-on, requesting `POST_NOTIFICATIONS` at launch. (b) A minimal "Recomendação diária" entry in the existing three-dots menu that explains the feature, requests permission, and starts the model download. (c) No scheduling until permission is granted. | (b), because a ~165 MB model plus daily notifications need consent. If you want zero new UI, (a) with a launch rationale dialog is the fallback. Persist the choice; never re-prompt after a denial. |
| **D4 — Recommendation history** | Step 2 | (a) Room table keyed by `articleId` with cascade delete and delivery/open timestamps. (b) A history table without a foreign key that survives article deletion. (c) One preference value holding the last article id. | (a): 7-day retention makes permanent history unnecessary, and the unique `articleId` prevents repeats. Document the deletion behavior. |
| **D5 — Refresh before recommending** | Step 8 | (a) Use only stored articles. (b) Best-effort `FeedRefreshService` refresh at the start of the daily run, ignoring failures. (c) A separate periodic refresh worker. | (b), with a bounded time budget and no network constraint on the worker, so offline still falls back to stored articles. This is a deliberate new background network use and must be recorded. |
| **D6 — Explanation failure** | Step 7 | (a) Skip the notification. (b) Send a generic non-AI explanation. (c) Send with only the title. | (a). The request explicitly forbids empty or misleading notifications; a generic line is a product fallback, not an AI explanation. |
| **D7 — Embedding cache** | Step 5 | (a) Room table with a `FloatArray` serialized as a BLOB, model id, dimension, and cascade delete. (b) A file cache. (c) Recompute every run. | (a): it keeps cleanup and invalidation with the article, and a 768-float vector is small. |
| **D8 — Interaction signals and weights** | Step 3 | (a) Use only existing data: opens (`lastReadAt`), recommendation opens, and podcast progress; treat opens as weak. (b) Add new dwell-time/reading-completion tracking. (c) Add save and explicit feedback first. | (a) now. “Reading” cannot currently be distinguished from “opening”; do not add tracking or save/feedback in this feature. Model signals as an extensible type so (b)/(c) remain cheap later. |
| **D9 — Background scheduler** | Step 10 | (a) WorkManager one-time work that reschedules itself for the next local 08:30. (b) WorkManager periodic 24-hour work. (c) `AlarmManager` exact alarms. | (a). Periodic work drifts and does not target 08:30; exact alarms add permission and battery policy complexity. 08:30 remains best-effort and must be documented as such. |
| **D10 — LLM availability** | Step 7 | (a) Skip the recommendation when the summary model is absent or failed. (b) Silently download the ~2.6 GB model in the background. (c) Send a non-AI explanation. | (a). Never start a large download silently. The user can install the model from an article screen; the feature resumes on later days. |

#### Implementation steps

Each step must leave the app buildable, keep existing behavior working, and
add deterministic JVM tests. The manual device checks are run by the user,
because native model inference and notification timing cannot be proven by
JVM tests.

- [ ] **Step 1 — Spike the embedding runtime and model (D1, D2).**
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

- [ ] **Step 2 — Recommendation history storage (schema v9, D4).**
  **Scope:** add a `recommendations` entity/table (article id with cascade,
  selected/delivered/opened timestamps, generated explanation, applied score
  or skip reason for debugging), DAO, domain model/mappers, and a small
  `RecommendationRepository` with methods to record, query, and mark
  delivery/open. Keep `ArticleRepository` focused on feed data rather than
  growing it into a catch-all. Add `MIGRATION_8_9` and export the schema. No
  scheduler, notification, or ranking code.
  **Outcome:** the app can durably remember what was recommended and whether
  it was delivered or opened, so duplicates and retries are safe.
  **Verify:** storage tests for insert, duplicate `articleId`, cascade delete,
  timestamps, and the v8→v9 migration preserving existing data; full suite
  and debug build pass.

- [ ] **Step 3 — Interaction model and interest profile (D8).**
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

- [ ] **Step 4 — Embedding inference wrapper and model delivery (D2).**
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

- [ ] **Step 5 — Embedding cache pipeline (schema v10, D7).**
  **Scope:** add an `article_embeddings` table (article id primary key and
  cascade, model id, dimension, vector BLOB, created time), DAO/repository,
  and a service that selects eligible articles with missing or stale
  embeddings, prepares bounded text through the existing sanitizer, computes
  in batches, and stores results. A changed model id or dimension invalidates
  old rows. Empty/insufficient content is skipped, not embedded. Cap the
  number of embeddings computed per run so a large first run cannot stall the
  worker; the rest are completed on later runs.
  **Outcome:** each eligible article has one reusable semantic vector; later
  daily runs avoid recomputation.
  **Verify:** tests for missing/stale selection, cache reuse, model-version
  invalidation, malformed vectors, empty content, cascade delete, and the
  v9→v10 migration; fake embedder only.

- [ ] **Step 6 — Candidate selection and ranking (pure).**
  **Scope:** implement `RecommendationRanker` over candidates that are
  unread, retained, not recently recommended, and have enough text for an
  explanation. Score a weighted combination of semantic similarity to the
  interest profile, recency, novelty/feed diversity, and content quality.
  Define a relevance threshold and deterministic tie-breaking. Cold start
  uses a recency/quality/diversity fallback with no semantic term, and still
  skips when the candidate is weak. Return either a selected article with a
  score breakdown or a typed `SkipReason`.
  **Outcome:** one explainable candidate or an explicit skip, not a random
  newest article.
  **Verify:** unit tests prove that an on-topic older article beats a newer
  off-topic one, read and recently recommended articles are excluded, empty
  content is excluded, cold start works, below-threshold yields `Skip`, and
  tie-breaking is stable. Use deterministic fixtures and hand-built vectors.

- [ ] **Step 7 — Explanation and notification text (D6, D10).**
  **Scope:** add a pt-BR recommendation prompt that receives only the article
  title, a bounded excerpt, and grounded interest context — up to three
  titles/feed names from the strongest recent interactions, not invented
  topic labels. Ask for one short sentence (for example, at most 30 words;
  start with a ~60-token cap). Reuse the existing LiteRT inference path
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

- [ ] **Step 8 — Daily recommendation orchestrator (D5).**
  **Scope:** a UI-independent `DailyRecommendationService` that optionally
  performs the best-effort refresh, builds the profile, ensures embeddings,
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

- [ ] **Step 9 — Notification delivery and tap navigation (D3).**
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

- [ ] **Step 10 — WorkManager scheduling at 08:30 (D9).**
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

- [ ] **Step 11 — Hardening, edge cases, documentation, and device review.**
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

#### Edge-case acceptance matrix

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
| WorkManager delayed (Doze/battery) | Deliver later that day if still valid; never deliver two recommendations for the same day. |
| Notification tapped twice / app already open | Navigate once to the same article; do not stack duplicate destinations. |
| Timezone or DST change | Recompute the next local 08:30; enforce at most one recommendation per local calendar day. |
| Process death mid-run | Persist selection before notification and use a stable notification id; a pending delivery is completed on retry, with no duplicate notification. |

#### Testing and documentation for this feature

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
- Update `ROADMAP.md` as each step completes, `DECISIONS.md` for every gate,
  and `LIMITATIONS.md` for known constraints. Do not duplicate their content.

### Post-MVP — OPML import/export and supporting refactors (approved, planned 2026-11-23)

**Status:** All steps completed 2026-11-23. A post-implementation review fixed
blank-title fallback, applied the feed-form name rule to imported names,
strengthened two tests, and clarified D4's MIME choice. Final verification:
536 JVM tests passing (0 failures) and debug APK assembling. Manual device
checks (both pickers, imported/exported file contents, TalkBack on the menu)
remain with the user. The daily recommendation above remains planned and is
separate work.

**Product goal:** The feeds page gains a three-dot menu matching the article
list's, with "Importar OPML" and "Exportar OPML". Import adds subscriptions
from a local OPML file chosen with the Android document picker; export writes
the current subscriptions to a local OPML file. Everything stays on the device:
no account, backend, or network call is involved.

**Scope:** one flat subscription list per operation, feed name and RSS URL only.
OPML folders are flattened and are not mapped to Feedbil tags; articles, tags,
read state, and history are not exported. Import does not fetch feeds: imported
feeds are refreshed by the existing refresh flow. URLs are validated locally
with `HttpUrlValidator`; duplicates are skipped by exact URL match against
stored feeds and URLs already seen in the same file. An existing feed's name is
never overwritten. Valid entries are imported even when others are invalid;
a malformed whole file changes nothing. Input is capped (~2 MB) and DOCTYPE
and external entities are rejected because the file is untrusted input.

#### Refactors before the feature

These are prerequisites, not scope expansion. Each leaves the app buildable and
is verified by the existing JVM suite before the next one starts.

- **R1 — Shared top-bar overflow menu.** `NavigationMenu`, `navigationMenuEdgeGap`,
  the 220–280 dp width constants, and the collapsed/expanded TalkBack labels
  currently live in `ArticleListScreen.kt`. Move them to
  `ui/common/TopBarOverflowMenu.kt` as one composable driven by a small item
  list (label string, icon drawable, click). Update `ArticleListScreen`,
  `ArticleListScreenA11yTest`, and rename `navigation_menu_*` strings to
  `overflow_menu_*`. Both pages then use one implementation instead of
  duplicated menu and measurement code.
- **R2 — One-shot feed-list events.** `FeedListUiState.deleteFailed` and
  `deleteFailureShown()` push a one-shot snackbar through state and callbacks
  threaded from NavHost to screen. Replace them with a `FeedListEvent`
  `SharedFlow` collected by `FeedListScreen`, mirroring `TagListViewModel`/
  `TagListScreen`. Delete failure and the new import/export messages then share
  one event channel. No behavior change.
- **R3 — Document I/O gateway.** Add `data/file/DocumentTextStore.kt` with
  `suspend` read/write of a SAF `Uri` through `ContentResolver` on
  `Dispatchers.IO`, mapping failures to typed results. Construct it from
  `applicationContext` in `AppContainer` and pass it to `FeedListRoute`. The
  ViewModel stays platform-free: import takes a `String`, export returns a
  `String`. File IO becomes testable with Robolectric temp files instead of
  living inside a Composable.

**Explicitly not refactored now:** URL normalization in `HttpUrlValidator`/
`FeedRepository.isUrlTaken` (would silently change existing add-feed duplicate
behavior) and a bulk-insert DAO method (OPML files are small; a loop reusing
`add` and `isUrlTaken` is sufficient).

#### Decisions (approved 2026-11-23)

| Gate | Decision |
| --- | --- |
| D1 — OPML parsing | Focused custom parser/writer (Android `XmlPullParser` plus a small pure attribute escaper). No new dependency and full control over untrusted input. A third-party OPML library was rejected: new dependency and R8 review for a format subset we do not need. `rssparser` does not parse OPML. |
| D2 — File picking | Storage Access Framework: `OpenDocument` for import, `CreateDocument` for export, launched with `rememberLauncherForActivityResult` in `FeedListRoute`. No permissions, no `MainActivity`/NavHost changes, works at `minSdk 26`. |
| D3 — Import rules | Local URL validation only; skip exact-URL duplicates and invalid entries; flatten folders; partial success with counts; malformed file is a no-op; 2 MB cap and no DOCTYPE. |
| D4 — Export rules | OPML 2.0 head with title "Feedbil" and one flat `<outline type="rss" text title xmlUrl>` per feed; suggested filename `feedbil-opml-<date>.opml`, MIME `text/x-opml`. No MIME fallback: SAF cannot distinguish a rejected type from a cancelled picker, so retrying with `application/xml` would re-prompt after every cancellation (refined 2026-11-23 during review). |
| R1–R3 | Approved as described above. |

#### Implementation steps

Each step must leave the app buildable, keep existing behavior working, and add
deterministic JVM tests. Manual device checks are run by the user.

- [x] **Step 1 — R1: shared overflow menu.** Extract the menu composable, edge
  gap calculation, width constants and state labels; switch the article list to
  it. **Verified 2026-11-23:** 503 JVM tests pass (0 failures) and the debug APK
  assembles; article-list menu behavior and a11y tests unchanged.
- [x] **Step 2 — R2: feed-list events.** Replace `deleteFailed` with
  `FeedListEvent` and remove the "shown" callback from Route and Screen (NavHost
  never passed it). **Verified 2026-11-23:** delete failures emit one-shot
  events, including repeated failures; 505 JVM tests pass (0 failures) and the
  debug APK assembles.
- [x] **Step 3 — R3: document I/O gateway.** Add `DocumentTextStore` with typed
  result values and a 2 MB read cap, wire it in `AppContainer`. **Verified
  2026-11-23:** Robolectric tests cover UTF-8 read/write, the byte cap, a missing
  document and a directory write; 510 JVM tests pass (0 failures) and the debug
  APK assembles. Robolectric's `file:` Uris do not emulate SAF truncation, so the
  write test checks content, not replacement of an existing document.
- [x] **Step 4 — OPML domain and service.** `OpmlParser` (nested folders,
  DOCTYPE rejection, 2 MB cap, explicit root-close check because Android's pull
  parser tolerates an unclosed root), `OpmlExporter` (escaping, control chars),
  typed result models, and `OpmlService` using `FeedRepository`/
  `HttpUrlValidator` for D3. Wired into `AppContainer`. **Verified 2026-11-23:**
  17 new JVM tests cover parser fixtures, invalid URLs, duplicates within a file
  and against storage, missing names (URL host fallback), exported text and
  empty lists; 527 JVM tests pass (0 failures) and the debug APK assembles.
- [x] **Step 5 — ViewModel.** Added `importOpml(content)`, `importFailed()`,
  `exportText()`, `exportSucceeded()` and `exportFailed()` with new
  `FeedListEvent` outcomes. The pt-BR snackbar strings and the Screen's event
  mapping were added here too, because the sealed `when` must stay exhaustive
  and the app buildable; Step 6 only adds the menu and SAF launchers.
  **Verified 2026-11-23:** 3 new tests cover imported counts, invalid documents
  and exported text; 530 JVM tests pass (0 failures) and the debug APK assembles.
- [x] **Step 6 — UI.** Feeds top bar uses `TopBarOverflowMenu` with the two OPML
  items and local vector icons; `FeedListRoute` launches `OpenDocument`/
  `CreateDocument` and delegates IO to `DocumentTextStore` on `Dispatchers.IO`;
  events drive snackbar messages. **Verified 2026-11-23:**
  `FeedListScreenA11yTest` covers the button name, expanded/collapsed state and
  both menu items; 536 JVM tests pass (0 failures) and the debug APK assembles.
  Manual device check of the real pickers and TalkBack remains with the user.
- [x] **Step 7 — Documentation and final checks.** `DECISIONS.md` records R1–R3
  and D1–D4 with alternatives and rationale; `LIMITATIONS.md` records flattened
  folders, no fetch validation, exact-URL duplicates, subscriptions-only export,
  the 2 MB cap and the SAF/device caveat; this roadmap is updated.
  **Verified 2026-11-23:** full JVM suite (536 tests, 0 failures) and debug APK
  assemble. The user still needs to run the manual device check listed above.

#### Acceptance criteria

- The feeds page has a three-dot menu that looks and behaves like the article
  list's, including TalkBack state labels and right-edge alignment.
- A user can import a local OPML file and see the feeds appear without adding
  them one by one; duplicates and invalid entries are reported, not silently
  invented.
- A user can export all stored feeds to an OPML file another reader can import;
  only subscription data is written.
- Import and export never leave the device and never call a remote AI service.
- Existing behavior (add/edit/delete feeds, refresh, reading) is unchanged after
  the refactors.
- Full JVM suite passes and the debug APK assembles; no check is marked passed
  without an actual run.

### Post-MVP — OPML import preview (2026-11-24)

Importing an OPML file now opens a preview dialog on the Feeds page before any
feed is stored. Each outline is shown with its name and URL: new feeds start
selected and can be excluded, while duplicates (already stored or repeated in
the file) and invalid entries are disabled with a short reason. Confirming stores
only the kept rows and reports imported plus skipped counts; cancelling leaves
storage untouched. A malformed document still reports a failure and changes
nothing; a valid document with no feeds reports that nothing was found. The
dialog follows the tag page's "Anexar a feeds" picker; only the checkbox row was
extracted, into `ui/common/CheckableRow.kt`, and both dialogs use it. No schema,
dependency, picker or navigation change was needed.

All 546 JVM tests pass (0 failures) and the debug APK assembles. Manual device
verification of the dialog layout and TalkBack is pending. Decision and
alternatives: `DECISIONS.md`; behavior limits: `LIMITATIONS.md`.

### Post-MVP — background downloads for episodes and the AI model (2026-11-24)

A new download subsystem lets the user download a podcast episode from the
mini-player and keeps the AI model transfer running after leaving the article
screen. Both use WorkManager with a data-sync foreground service, one resumable
OkHttp downloader and Room schema v9 (`downloads` table). Progress and
completion notifications use a dedicated channel; a one-time rationale popup
precedes the `POST_NOTIFICATIONS` request, and denying it does not stop the
download. Completed episodes play from the local file with streaming as
fallback. The model popup gains "Continue lendo" so closing it no longer
cancels the transfer; "Cancelar download" still aborts it.

Work was split into five buildable steps: (1) downloader, notifications and
dependency/permission pins; (2) schema v9, repository, worker and cleanup;
(3) episode UI, permission flow, offline playback and notification deep link;
(4) model moved onto the same subsystem; (5) documentation and device review.
`DECISIONS.md` records the alternatives and the superseded decisions;
`LIMITATIONS.md` records the platform and storage constraints. Verified
2026-11-24: all 575 JVM tests pass (0 failures) and both debug and release
APKs assemble. Manual checks of background behavior, notifications, offline
playback and TalkBack remain with the user.

### Post-MVP — episode download icon beside the AI summary icon (2026-11-24)

The episode download control moved out of the bottom mini-player into the
article metadata row, as an icon immediately to the left of the AI sparkles
button (shown only when the article has audio). One state-driven button keeps
all three actions: download arrow for not-downloaded/failed, a small circular
progress ring with the percentage in its state description while
queued/downloading (tap to cancel), and a done icon when completed (tap to
remove). The bottom bar now holds only chapter, scrubber and play/pause; the
notification-denied caption moved under the metadata row. No ViewModel, Room,
schema or string-behavior change was needed; the unused
`download_episode_done` string was removed. Compose semantics tests cover icon
placement, each state's label/action, exposed progress and the caption. A
review found two issues that were fixed: the ring's own progress semantics are
now cleared on a wrapper so TalkBack sees only the button's state description,
and an unknown/zero total shows an indeterminate spinner instead of a frozen
0% ring (the production worker does not yet persist the total). All 587 JVM
tests pass (0 failures) and both debug and release APKs assemble. Manual
device verification of the icon alignment, progress ring and TalkBack is
pending. No `DECISIONS.md` entry: this is a presentation change using existing
patterns.

### Post-MVP — confirm episode download removal (2026-11-24)

Tapping the completed-download icon now opens a confirmation dialog before the
file is deleted, mirroring the feed-delete dialog ("Remover download?" with an
explanation, "Remover" and "Cancelar"). This protects against a mis-tap on the
icon placed immediately left of the AI summary button. The flag is UI-local to
`ArticleDetailScreen`, like `feedPendingDeletion`; cancelling or dismissing
leaves the download intact, and only confirming calls the existing ViewModel
callback. Cancelling an in-flight download stays immediate because it is
reversible. Compose tests cover the dialog text, no removal before confirmation,
confirm, cancel and the initial hidden state. All 590 JVM tests pass (0 failures).
Manual device verification of the dialog and TalkBack is pending. No
`DECISIONS.md` entry: this reuses the approved AlertDialog pattern.

## 9. Post-MVP proposals

Ideas collected in `roadmap-rascunho.md`. Except for entries explicitly marked
as approved, they are **not approved or implemented**; each needs its own
decision and milestone. The daily recommendation above is approved and adds a
scheduled background run, which supersedes the "no background work" part of
the Milestone 4 decision for that run only. The regenerate-button proposal was
resolved by removing regeneration — see the 2026-11-21 sparkles-icon entry
above.

**Feed management**

- ~~OPML import/export.~~ Approved and planned — see the 2026-11-23 entry in §8.

**Reader and article list**

- Show the feed name instead of "Artigo" in the article detail top bar.
- Show "Feedbil" instead of "Artigos" in the article list top bar.
- Show an end-of-news indicator when the reader reaches the last article.
- Replace the refresh button with pull-to-refresh.
- ~~Group articles by date in the list, in the style of a Nubank card section.~~
  Implemented — see the 2026-11-21 post-MVP entry above (sticky day headers
  with a rounded card per day).
- ~~Render HTML tables in article content.~~ Implemented — see the
  2026-11-21 post-MVP entry above (tables plus heading/list/quote styling).
- Add infinite scroll that loads more articles as the user scrolls.
- ~~Move the summary action into the metadata row next to "Publicado em …" and
  "Por …", right-aligned and icon-only (AI sparkles). Remove the separate
  regenerate button, since the same model produces the same summary.~~
  Implemented — see the 2026-11-21 post-MVP entry above.

**Sharing and appearance**

- Add an action to share a feed.
- ~~Change the primary color and apply it consistently to every colored UI
  element.~~ Implemented — see the 2026-11-21 post-MVP entry above (the palette
  is now complete and explicit; the accent itself stays green).

**Tags, filtering, and search**

- ~~Create tags and assign them to feeds. Tags are name-only.~~ Implemented with
  a colour as well — see the 2026-11-22 tags entry above.
- ~~Show a tag picker below the feed form when adding a feed; selecting a name
  creates the tag if it does not exist yet.~~ Implemented — see the 2026-11-22
  tags entry above (picker above the name field, also available when editing).
- ~~Replace the refresh button with a filter control that opens an accordion to
  filter by one or more tags.~~ Implemented — see the 2026-11-22 tags entry above
  (a new button beside refresh, which is kept).
- ~~Filter articles by a specific feed.~~ Implemented — see the 2026-11-22
  post-MVP entry above (hamburger filter drawer, clear-filter banner, `ArticleFilter`).
  Session-only; tags filtering is implemented separately.
- Search posts.

**Background work, audio, and on-device discovery**

- Sync feeds in the background at a configurable interval (minutes, hours, or
  days).
- ~~Add a simple podcast player.~~ Approved and planned — see the 2026-11-21
  post-MVP section above.
- ~~Explore Gemma 2 embeddings for a daily scheduled recommendation of one
  relevant unread article.~~ Approved and planned — see the 2026-11-23 daily
  personalized recommendation section above.
- Explore Gemma 2 embeddings for related unread articles shown at the end of an
  article.
- Use a small on-device model to translate posts.
