# Decisions

Approved technical decisions, in the order they were made. Each entry
records the date, the alternatives considered, and the rationale.

## 2026-11-18 — Always-dark OLED theme

**Decision:** The app ships a single, always-dark theme built on true
black (`#000000` background/surface) with muted, low-saturation accents.
Dynamic (wallpaper-based) color is not used.

**Alternatives considered:**

1. System-following light/dark with a custom OLED-friendly dark palette.
   Respects the system setting, but doubles the surface to design,
   test, and maintain for an MVP, and light mode adds bright-surface
   risk the product explicitly wants to avoid.
2. System-following with dynamic color on Android 12+ (template
   default), falling back to a custom scheme below that. Pros: coherent
   with the user's wallpaper on modern devices. Cons: loses control over
   darkness — dynamic dark schemes are not true-black, which defeats the
   OLED goal on exactly the devices that matter most.
3. Always-dark OLED (chosen). Pros: simplest, consistent with the
   product constraint ("OLED-friendly dark theme; avoid unnecessary
   bright surfaces"), no light-theme audit burden. Cons: ignores the
   system setting; users who prefer light mode have no in-app option in
   the MVP.

**Rationale:** The OLED/true-black requirement is a stated product
constraint (ROADMAP.md §0). One theme means one set of colors to verify
for contrast, focus order, and font scaling (milestone 8). A light theme
can be added post-MVP if user demand justifies it.

**Consequences:** `FeedbilTheme` has no `darkTheme`/`dynamicColor`
parameters. The window theme (`themes.xml`) parents a dark platform
theme so there is no light flash before Compose draws. The default
Android Studio launcher icon is intentionally kept as a placeholder
(confirmed with the toolchain baseline on 2026-11-18).

## 2026-11-18 — Toolchain baseline confirmed; minSdk raised to 26

**Decision:** The Android Studio template toolchain is confirmed as-is,
with one active change: `minSdk` is raised from 24 to 26 (Android 8.0,
"Oreo"). Single `:app` module. AGP 9.5.1 with built-in Kotlin (no
separate `kotlin-android` plugin), `compileSdk`/`targetSdk` = 37, Java
11 source/target compatibility, Gradle 9.6 wrapper, Gradle daemon JVM
toolchain 25 with foojay auto-provisioning, configuration cache,
`kotlin.code.style=official`. Build/tests/launch verified on Windows
(see Milestone 1 in `ROADMAP.md`).

**Alternatives considered (minSdk):**

1. Keep 24: widest reach, but `java.time` (needed for RSS publication
   dates) requires API 26 or core-library desugaring.
2. 28+: more modern APIs, but no need for an RSS reader, and cuts real
   users for no benefit.
3. **26 (chosen):** native `java.time` with zero desugaring setup;
   Android 7.x is <2% of devices in 2026.

**Alternatives considered (project structure):** multi-module (`:core`,
`:data`, `:ui`) — stronger isolation, but wiring/config overhead with
no MVP payoff; boundaries can be extracted later. Single module kept.

**Rationale:** The template builds and runs on the target Windows
machine; each change from it adds maintenance without MVP benefit. minSdk
26 is the one change with a concrete payoff (date-time parsing).

## 2026-11-18 — Light layered architecture, manual construction (no DI)

**Decision:** The app uses a light layered architecture: Compose UI
observes ViewModel state, small repository classes hide Room and the
network stack. No domain/use-case layer until complexity demands it.
Dependencies are constructed manually (app-level container / constructor
defaults); no DI framework.

**Alternatives considered (architecture):** plain Compose state +
ViewModel without repositories — storage/network/AI would blur by
Milestone 3 and testing suffers; full Clean Architecture — premature
interfaces and mapping for MVP scope.

**Alternatives considered (DI):** Hilt — compile-time checked but adds
KSP/generated code and learning curve; Koin — lighter, still a runtime
framework. Manual construction is transparent and sufficient for the
handful of objects this app creates; tests can substitute fakes.

**Consequences:** Screens never touch Room or the HTTP client directly.
If the object graph grows, Hilt can be adopted later without changing
the layer boundaries.

## 2026-11-18 — Room for local persistence

**Decision:** Feeds and articles are stored in Room 2.8.5 (runtime plus
the KSP compiler) in the on-device database `feedbil.db`, version 1.
Repositories own all database access. `room-testing` is used for
storage tests and schemas are exported to `app/schemas`.

**Alternatives considered:**

1. SQLDelight — SQL-first with compile-checked queries and no
   annotation processing, but less conventional for an Android-only
   app and a different migration story for no MVP benefit.
2. Hand-written SQLite via `androidx.sqlite` — no codegen, but cursor
   mapping and the retention queries would be hand-rolled in several
   places.
3. JSON/DataStore files — trivial to start, but no querying or
   ordering; retention and duplicate detection become app logic and
   every write rewrites the whole file.

**Rationale:** Retention is a query problem ("expired by age" and "keep
the newest N"), and `@Transaction` lets an insert batch and the
following prune commit atomically. Room also gives observable queries
for Milestone 4 and migration tooling we must document anyway.

**Consequences:** The build gains its first annotation processor. KSP
2.3.1+ is required for AGP 9's built-in Kotlin; the project uses KSP
2.3.14 and verified the build on 2026-11-18.

## 2026-11-18 — Article identity and duplicate detection

**Decision:** Local identity is a `Long` autoincrement primary key. An
entry is a duplicate when the feed already holds the same `link` or the
same non-null `guid`, enforced by two unique indexes —
`(feedId, link)` and `(feedId, guid)` — with inserts using
`OnConflictStrategy.IGNORE`. SQLite treats `NULL` as distinct in unique
indexes, so articles without a guid coexist freely. Existing rows are
never overwritten on refresh, and entries without a link are not stored
because the MVP cannot open or share them.

**Alternatives considered:**

1. Synthetic `dedupeKey` column (`guid` else `link`) — one index and one
   rule, but it buries the article URL inside a derived string and adds
   a column that describes nothing the user sees.
2. `link`-only uniqueness — simplest, but an article re-published under
   a new URL (tracking parameters, `http`→`https`, edited slug) would be
   stored again, which is exactly what `guid` exists to prevent.
3. Repository-level "check then insert" — flexible matching, but the
   invariant would live in code rather than storage.
4. UUID string identities — portable identity with no benefit while
   there is no sync, at the cost of larger indexes.

**Rationale:** Two indexes over real columns keep the database as the
authority, so no write path can bypass duplicate detection.

**Consequences:** Two entries with different guids but the same link
merge into one row. Normalization is trim-only, so the same article
under a URL with changed query parameters is stored twice; recorded in
`LIMITATIONS.md`.

## 2026-11-18 — Publication date policy

**Decision:** `articles.publishedAt` is always present. It holds the
feed-provided date when one parses, and otherwise the time the entry was
stored. Future dates are accepted as given. The 7-day rule deletes rows
strictly older than the cutoff; a row exactly 7 days old is retained.

**Alternatives considered:**

1. Nullable `publishedAt` with a separate observation timestamp used
   only for ordering and retention — the most honest model, but it was
   rejected in favor of always having a date to display.
2. Treat dates more than 24h in the future as missing — protects against
   misconfigured feeds at the cost of another special case.
3. Drop entries without a usable date — loses many real articles.

**Rationale:** Ordering and retention need a value for every article;
undated feeds are common. Freezing the fallback at insert time (instead
of evaluating "now" when querying) keeps undated articles from looking
permanently fresh.

**Consequences:** This is a deliberate exception to "never invent feed
data": the list may show the observation time as an article's date, and
the stored value cannot be distinguished from a real one later. Noted in
`LIMITATIONS.md`.

## 2026-11-18 — Read tracking and unread-first retention (scope addition)

**Decision:** Articles carry `lastReadAt: Long?` — `null` means the user
has never opened the article, any value is when they last did. When a
feed exceeds 100 articles, retention keeps unread articles in
preference to read ones, then the newest by `publishedAt`. The 7-day
expiry ignores read state.

**Alternatives considered:**

1. Boolean `isRead` — less information for the same column cost; the
   timestamp also answers "when" for future features.
2. No read tracking in the MVP (the original scope) — retention would be
   purely recency-based.

**Rationale:** Requested during Milestone 2 so that the cap does not
discard articles the user has not seen yet.

**Consequences:** Read state is an approved MVP addition; `ROADMAP.md`
§0 and §5 were updated. Opening an article must record `lastReadAt`
(Milestone 5) and the list should reflect read state (Milestone 4).
Retention ordering is intentionally not the same as list ordering.

## 2026-11-18 — Domain models separate from Room entities

**Decision:** `domain/model` holds plain `Feed` and `Article` classes;
Room entities live in `data/local/entity` with small extension-function
mappers. Repositories expose domain types only.

**Alternatives considered:** Exposing entities directly — fewer files,
but Room annotations would leak into UI, AI, and parsing code, and the
storage shape would become the app's model.

**Rationale:** Milestone 4's parser needs a storage-free target, and
storage details (indexes, nullability of `lastReadAt`, etc.) should not
dictate the UI model. Two classes and two mappers are cheap now.

**Consequences:** Mapping must be updated whenever the schema changes.

## 2026-11-18 — Migrations: exported schemas, no destructive fallback

**Decision:** Room exports schemas to `app/schemas` via the KSP
`room.schemaLocation` argument, and version 1 is committed. Every
version bump ships a hand-written migration. There is no
`fallbackToDestructiveMigration()`.

**Alternatives considered:** Destructive fallback during development
(faster, but a released build would silently delete the user's feeds),
and Room auto-migrations (useful later, but they cannot express every
change and are not needed for version 1).

**Rationale:** Losing local-only data is unrecoverable — there is no
account or backup to restore from — so failing loudly is preferable.

**Consequences:** Schema JSON files are reviewed like code. Milestone 4's
`lastFetchedAt` column will exercise the first real migration.

## 2026-11-18 — Storage tests on the JVM with Robolectric

**Decision:** DAO, repository, and retention behavior are tested with
Robolectric 4.18.1 and in-memory Room in `testDebugUnitTest`. A
file-backed database test closes and reopens the database to prove data
survives a restart. No instrumented database tests are added for now.

**Alternatives considered:** Instrumented `androidTest` only — real
SQLite, but the documented default test command would not cover storage
and every run would need a device. Running both — more confidence, more
setup, duplicated coverage.

**Rationale:** The tests the roadmap requires (retention, duplicates,
relations) run in the default command and stay deterministic.

**Consequences:** The first test run downloads Robolectric's Android
simulator jars. Tests follow the project's `targetSdk` (currently 37);
if a future SDK is not yet supported by Robolectric, pin
`@Config(sdk = [...])`.

## 2026-11-19 — RSS/Atom parsing with rssparser 6.1.2

**Decision:** Feed XML is parsed with
`com.prof18.rssparser:rssparser` 6.1.2, used through `FeedFetcher`. The
project's own code never touches the XML parser. rssparser also supplies
the HTTP call it makes, so it is given the app's shared OkHttp client
(`RssParserBuilder(callFactory = httpClient)`).

**Alternatives considered:**

1. Android's `XmlPullParser` with hand-written RSS and Atom mapping — no
   dependency, but feeds in the wild vary (RSS 1.0/2.0, Atom, RDF,
   namespaced Media/ITunes/YouTube elements, CDATA, entity quirks), and
   mapping them correctly is a large, permanently maintained surface.
2. `rome`/`ROME` (Java) — mature but JVM-oriented, dated API, large
   dependency, and weaker Kotlin interop.
3. `kxml2` — a parser only; the mapping would still be ours.
4. rssparser (chosen) — Apache-2.0, Android-tested, covers RSS and Atom
   with typed models.

**Version pin:** 6.2.0 is compiled with Kotlin 2.4 metadata, which the
Kotlin 2.2 compiler bundled with AGP 9.5.1 cannot read (it reads up to
2.3). 6.1.2 is the newest release that compiles cleanly here; it targets
the OkHttp 4.12 API, whose `okhttp3.Call.Factory` supertype is still
present in OkHttp 5.5.1, so no older HTTP stack is pulled in.

**Consequences:** Parsing errors are the dependency's own exception types
(`RssParsingException`, `IllegalArgumentException`), mapped to
`FeedFetchResult` so UI code never sees them. `rssparser` uses
`XmlPullParserFactory`, which on the JVM resolves to the Android
implementation only under Robolectric, so parser tests run with
Robolectric. A feed the parser rejects is reported as "not a feed"
without being stored.

## 2026-11-19 — One OkHttp client for all feed requests

**Decision:** A single `OkHttpClient` (`FeedHttp.newClient()`) is created
by `AppContainer` and shared by rssparser. It sets a descriptive
`User-Agent`, a 10 s connect timeout, a 15 s read timeout, and a 20 s
whole-call timeout.

**Alternatives considered:** Default OkHttp timeouts (5 calls × 10 s can
leave the form spinning for minutes), per-request clients (reopens
connection pools), `HttpURLConnection` (no timeouts sharing, no
interceptors), Ktor (a second HTTP abstraction).

**Rationale:** One pool, one set of timeouts, and one place to add
headers. rssparser's own downloader does not set a `User-Agent`; the
interceptor covers both the parser and any future request.

**Consequences:** Raising the timeout is a single constant change. All
failures are mapped to `FeedFetchResult` — `HttpError(code)`,
`NotAFeed`, `Timeout`, `Network`, `InvalidUrl`, `Unknown` — and
cancellation is rethrown so a closed screen cancels its request.

**Correction (2026-11-19 review):** rssparser runs its download and parse in
internal `SupervisorJob` coroutines that do not inherit the caller's `Job`.
Cancellation is still rethrown, but it is observed only after the parser
finishes, so closing a screen does not actually abort the request. Recorded in
`LIMITATIONS.md`.

## 2026-11-19 — Strict add-feed validation before saving

**Decision:** Adding a feed validates the name and URL locally, rejects
a URL already stored, then fetches and parses the feed. Nothing is
persisted unless the fetch succeeds. A reachable feed that parses with
zero items is accepted (a new blog legitimately has no posts). The name
is required, trimmed, and capped at 80 characters; the URL must be an
absolute `http`/`https` URL with a host.

**Alternatives considered:**

1. Save first and validate in the background — keeps the tap instant,
   but leaves a broken feed imitating a working one until refresh.
2. Save on URL validity only and surface fetch errors in the list — the
   same problem, plus it lets a typo stay forever.
3. Save on failure with a "retry" flag — more state for no MVP benefit.

**Rationale:** A list of feeds that silently fail to download is worse
than a clear "I could not fetch this" at add time, and the user is
already looking at the form when the error occurs.

**Consequences:** Feeds cannot be added offline. Editing an existing feed
does not re-fetch unless its URL changed, so renaming works offline. A
duplicate URL is rejected by a repository check before fetching, and
still caught by the unique index if two writes race
(`DuplicateFeedUrlException`).

**Scope:** Milestone 3 validates reachability only; articles are stored
in Milestone 4. Fetching runs in `Dispatchers.IO` and every failure has
a pt-BR message.

## 2026-11-19 — Navigation Compose with string routes

**Decision:** Screens are hosted by `FeedbilNavHost` using Navigation
Compose 2.10.2 and plain string routes: `feeds` and
`feedForm?feedId={feedId}`. ViewModels are created at the destination
with `viewModel { }` and explicit constructor arguments from
`AppContainer`.

**Alternatives considered:** A single `when` over enum state (fine for
two screens, but back handling, saved state, and future screens are
hand-rolled); type-safe routes with serializable argument classes
(cleaner at scale, but one optional `Long` does not justify the extra
ceremony yet).

**Rationale:** Two destinations, one optional argument, and a form that
serves both add and edit. String routes are the smallest thing that
works and are easy to replace later.

**Consequences:** The feed id travels as `LongType` with
`Feed.UNSAVED_ID` as default, so the same form covers add and edit. The
feed list is the start destination. Migrating to type-safe routes is
contained to `FeedbilNavHost`.

## 2026-11-19 — Cleartext HTTP feeds are allowed

**Decision:** The manifest enables a network security config with
`cleartextTrafficPermitted="true"`, so `http://` feeds work.

**Alternatives considered:** HTTPS-only — safer, but many blogs are
still served over plain HTTP and would simply fail to add; allowing
cleartext app-wide (the manifest default on old target SDKs, but not on
modern ones) — same effect without an explicit, documented file.

**Rationale:** The MVP reads public feeds the user explicitly chooses;
blocking `http` would reject valid feeds with an error the user cannot
fix. The setting is declared in one file
(`res/xml/network_security_config.xml`) instead of relying on a
deprecated manifest default.

**Consequences:** Feed requests may travel unencrypted. No app data
other than the feed request is sent. Recorded in `LIMITATIONS.md`.

## 2026-11-19 — Articles-first home, feeds as a secondary screen

**Decision:** The start destination is the combined article list. Feed
management stays on the existing `feeds` screen, reached through a top-bar
action and with a back arrow. Article rows are display-only in M4; opening
an article arrives with M5.

**Alternatives considered:**

1. Feeds-first (keep the M3 home and add a per-feed article screen) — a small
   change, but two taps to read, no combined inbox, and a redundant "source"
   column.
2. Bottom tabs for Articles and Feeds — discoverable but more navigation UI
   and duplicated top-level state for only two destinations.
3. Articles-first (chosen) — reader-first, matches the requirement to show the
   source/feed on each row, and needs no per-feed article screen.

**Rationale:** M4 is the first milestone where the user comes to read, not to
manage subscriptions. The feed list remains one tap away for management.

**Consequences:** The start destination changed; existing feed-list navigation
gained a back action; string routes made this change local to
`FeedbilNavHost`.

## 2026-11-19 — Refresh triggers: launch plus manual, no background

**Decision:** All saved feeds are refreshed automatically once when the
article list first appears after the app process starts. Every later refresh
is an explicit top-bar action. There is no timer, no refresh on returning to a
still-running app, no pull-to-refresh, and no WorkManager job in M4.

**Alternatives considered:**

1. Manual only — simplest and predictable, but a fresh install with feeds
   added in M3 would show no articles until the user discovers the action.
2. Automatic on every resume when data is older than a time window — fresher,
   but needs a staleness policy and throttling, and causes network use every
   time the user returns to the app.
3. Periodic WorkManager refresh — runs while the app is closed, but Android
   makes intervals inexact and adds dependency/worker/retry complexity.
4. Launch once plus manual (chosen).

**Rationale:** The user asked for the smallest useful rule and explicitly
deferred background work. Keeping the refresh logic in a UI-independent
`FeedRefreshService` means a future worker can call the same method without
changing storage or refresh code.

**Consequences:** This supersedes the M3 "manual refresh only for the MVP"
decision. Returning to a backgrounded app whose process is still alive relies
on manual refresh; a failed launch refresh is not retried automatically.
An app opened with no feeds skips the automatic refresh entirely.

## 2026-11-19 — Persist the last successful fetch time

**Decision:** `feeds.lastFetchedAt` is a nullable `INTEGER` added in schema
v2 with a hand-written `MIGRATION_1_2`. It is set after a successful refresh
or after initial articles are stored on add/URL change. Existing feeds start
as `null`. The feed list displays "Nunca atualizado" or "Atualizado em …".

**Alternatives considered:** In-memory-only state (lost on restart), a
separate metadata table (more schema for one value), and DataStore (a new
dependency and two sources of truth).

**Rationale:** Staleness must survive restarts for users to judge whether a
feed is still working, and a future background trigger needs persisted state.
The migration path is exercised and tested now rather than under time pressure
later.

**Consequences:** Schema 1 and 2 JSON files are committed; destructive
fallback remains forbidden. Per-feed failures are still session-only, so after
a restart a long-failing feed is visible only through an old `lastFetchedAt`.

## 2026-11-19 — Store initial articles on add and URL change

**Decision:** The feed-validation fetch is reused: after a new feed is saved,
or after an existing feed's URL changes, its parsed items are mapped and stored
immediately with that feed's id. Renaming only never fetches. If article
storage fails, the feed remains saved and the next refresh heals the gap.

**Alternatives considered:** Require a manual refresh after adding (wastes the
fetch and shows an empty list), wrap feed and articles in one transaction
(across two repositories, which complicates the established boundaries), and
delete old articles when a URL changes (silent data loss).

**Rationale:** A new subscription should show content immediately without a
second request; retention will remove stale articles from a replaced URL
without deleting user history by hand.

**Consequences:** A feed can exist with `lastFetchedAt = null` if the initial
store failed; that is intentional and self-healing.

## 2026-11-19 — Feed item mapping and missing fields

**Decision:** An entry is stored only when it has a non-blank `link`. Trimmed
blank values become `null`; titles are never derived from the URL or the
description. A missing title renders as the localized "Sem título". Dates are
parsed from RFC 1123/RFC 822 and ISO 8601; unparseable or missing dates use the
observation time as already decided. HTML is stored as supplied and rendered
as plain text in the list.

**Alternatives considered:** Use the link as a title, derive a title from the
description, drop undated entries, or format dates with the device locale.

**Rationale:** "Never invent article data" is a product constraint; the
placeholder is explicitly a UI label, not feed data. Accepted date formats
cover the RSS and Atom variants seen in the fixtures without a date library.

**Consequences:** Some feeds legitimately show "Sem título". HTML sanitization
and full-text rendering are deferred to M5. Dates use pt-BR `dd/MM/yyyy, HH:mm`
in the device time zone, matching the app's fixed UI language.

## 2026-11-19 — Refresh orchestration, concurrency, and failure UX

**Decision:** `FeedRefreshService` fetches at most four feeds concurrently,
serializes triggers with a process-level mutex, and returns a `RefreshSummary`
with typed per-feed failures. Storage failures are isolated per feed; existing
OkHttp timeouts (10 s connect, 15 s read, 20 s call) are reused and there is no
automatic retry or conditional GET/ETag. Stored articles stay visible while a
refresh runs and after it fails; failures appear in a dismissible banner with
a details dialog and a retry action.

**Alternatives considered:** Sequential refresh (slower with many feeds),
unbounded parallel requests (server and battery unfriendly), automatic retry
with backoff (long waits and repeated load), hiding the list behind a full
spinner (hides already available content), and putting orchestration in the
ViewModel (harder to reuse from a future background worker).

**Rationale:** Each feed is independent, and the UI needs clear partial-failure
feedback without losing reading material. The service depends only on
repositories and a fetch function, so tests use fakes and no live feeds.

**Consequences:** A dead feed is retried only when the user refreshes or on the
next app process launch. Refresh always downloads the full feed; bandwidth is
acceptable at MVP scale. A concurrent manual tap during a refresh is ignored
by the ViewModel and serialized by the service.

## 2026-11-19 — Combined article query and ordering

**Decision:** A Room join exposes `ArticleListItem(article, feedName)` as a
`Flow`, ordered by `publishedAt DESC, id DESC`. Read state is shown with an
unread dot and a bolder title; there is no read filter or mark-as-read action
in M4.

**Alternatives considered:** Per-feed queries only (the articles-first home
needs a combined list), a view with a copied feed name (would go stale on
rename), and read/unread filtering (not in the MVP scope).

**Rationale:** Room invalidates the joined query when articles or feeds
change, so refresh, renames, deletes, and later read-state updates all appear
without manual reloads. Retention ordering is intentionally different: the
storage trim keeps unread articles first, while the list orders purely by date.

**Consequences:** Read state cannot be changed from the M4 screen; M5 will
record it when an article is opened and the indicator will update through this
same Flow.

## 2026-11-19 — Article content rendering: Compose + Coil, images online-only

**Decision:** The detail screen renders feed HTML as Compose text blocks and
images. A pure-Kotlin `ArticleContentFormatter` parses the stored
`contentHtml` (falling back to `description`) into paragraphs and image blocks.
It keeps `b`/`strong`, `i`/`em`, `u`, `br`, paragraph/list breaks and `http(s)`
links, decodes common and numeric entities, and drops scripts, styles,
iframes, images and links with any other URL scheme. Coil 3.3.0 with its OkHttp
network fetcher loads `<img src>` URLs from the feed. Images are **not**
downloaded or stored locally: offline reading shows a neutral experience
without images. Only images already present in the stored HTML are used;
`RssItem.image`/enclosure URLs are not stored or rendered.

**Alternatives considered:**

1. Plain text only — safest and smallest, but the user rejected dropping
   images, which are a requirement.
2. Sanitized `WebView` — easiest way to get images, formatting and links in
   one renderer, but heavy, memory-hungry, awkward to unit-test, and needs a
   locked-down configuration (no JavaScript, `http(s)` only).
3. Third-party Compose HTML library — another dependency with no concrete
   benefit over a focused parser for the small tag set we need.
4. Download images at refresh and store them on-device — real offline images,
   but needs bounded downloads, file storage, pruning and a v3 schema
   migration. Deferred as a separate piece of work.
5. Coil 3.6.x — uses Kotlin 2.4 metadata that this project's Kotlin 2.2
   compiler cannot read; 3.3.0 is the newest compatible line.

**Rationale:** The user confirmed that showing images is a must-have, but that
loading them on demand (not offline) is acceptable. Reusing the HTML already
stored avoids a schema change, and a pure-Kotlin parser keeps the security-
relevant logic directly unit-testable.

**Consequences:** Reading works offline for text; images require a network
connection. An image request goes to whatever host the feed names, which may
be a tracker. Images inside a sentence are hoisted to their own block instead
of flowing inline; this keeps layout simple and lets images size naturally.
The "Conteúdo fornecido pelo feed" caption makes clear the app shows RSS
content, not the publisher's full page. A malformed skipped tag without a
closing tag no longer truncates the article: parsing continues after its
opening tag, so its body may appear as plain (non-executable) text.

## 2026-11-19 — On-device AI: LiteRT-LM 0.16.1, public Gemma 4 E2B, in-app download

**Decision:** Summaries run locally through the LiteRT-LM Kotlin API
(`com.google.ai.edge.litertlm:litertlm-android:0.16.1`) on the CPU backend.
The single fixed model is `litert-community/gemma-4-E2B-it-litert-lm` /
`gemma-4-E2B-it.litertlm` (2,588,147,712 bytes, Apache-2.0). The app downloads
it anonymously from the Hugging Face `resolve/main` URL into `filesDir`, with a
progress indicator and an expected-size check; no account, token or file
import is needed. The model picker/settings idea is explicitly deferred.

**Runtime version:** 0.16.1 is the newest release whose Kotlin metadata (2.3.0)
the project's Kotlin 2.2.10 compiler can read; 0.17.0–0.18.1 carry 2.4.0
metadata and need Kotlin 2.3+. This is the same pinning pattern used for
rssparser and Coil. Upgrading the AGP/Kotlin toolchain was rejected for now:
it would invalidate the confirmed baseline and several existing pins.
Gemma 4 is supported at this runtime version (its README at tag v0.16.1 shows
`gemma-4-E2B-it.litertlm`, and support landed in v0.11/v0.13).

**Alternatives considered (model):**

1. Gemma 3 1B IT int4 (~529 MB) — the best small-model quality, but its
   Hugging Face repo is gated: the `resolve` URL returns 401 without a token,
   which would require an HF account and contradict the no-account decision.
2. Qwen3-0.6B (~614 MB, Apache-2.0, public) — good size and license, but its
   `.litertlm` file requires LiteRT-LM 0.18+, i.e. a Kotlin toolchain upgrade.
3. Gemma 4 E2B (chosen) — public, anonymous download, modern model, works on
   the pinned runtime. Cost: ~2.59 GB download and ~1.7 GB peak CPU RAM.

**Alternatives considered (delivery):**

1. Bundle the model in `assets/` — offline from first launch, but a 2.59 GB
   APK is impractical and the model could not be updated independently.
2. Manual file import — no network code, but the most setup friction.
3. Gallery-style HF browser login + WorkManager background download — best
   UX, but OAuth registration, secure token storage and a worker with
   notification are a separate milestone's worth of work.
4. Anonymous in-app streaming download (chosen) — reuses OkHttp with a
   dedicated long-timeout client, verifies the byte count before the engine
   sees the path, and writes through a `.part` file so a cancelled or failed
   download never leaves a corrupt model behind.

**AI contract:** The entire feed-provided text is used (HTML stripped by the
M5 sanitizer, `contentHtml` preferred over `description`); there is no
dedicated AI truncation yet, but the M5 sanitizer's existing 200,000-character
cap still applies. The user asked to tune limits after real use. Output is pt-BR,
bounded to ~200 tokens (roughly 2–3 sentences), uses low-temperature sampling
and a system instruction that forbids invented facts, markdown and preambles,
and explicitly treats article text as data so embedded instructions are
ignored. Output is always labeled "Resumo gerado por IA". The summary lives in
ViewModel memory only; reuse/caching for sharing is Milestone 7's decision.

**Consequences:** An engine is created lazily on the first summary and reused
afterwards, serialized by a mutex; generation uses the runtime's async Flow so
leaving the screen can cancel it via `cancelProcess()`, and native `Error`s
(such as `UnsatisfiedLinkError` on 32-bit ABIs) are caught and mapped to a
typed error rather than crashing. The `file` domain is excluded from Android
Auto Backup in both backup rule files so the ~2.59 GB model is never backed up;
the local database is still backed up. Long articles may exceed the effective
context and surface a specific error rather than a crash. Reading, share and
feed features do not depend on the model being present.

**Deferred:** model selection UI, persistent summaries, background download,
and GPU/NPU backends.

## 2026-11-19 — Milestone 7: sharing

**Decision:** Sharing uses a plain `Intent(Intent.ACTION_SEND)` with
`type = "text/plain"` and `Intent.createChooser(...)`; no new permission or
dependency. The article screen shows one share icon in the top bar that opens
a two-item dropdown: "Compartilhar" (normal) and "Compartilhar com resumo de
IA" (AI). AI sharing reuses a summary already generated in this screen's
ViewModel; if none exists and the model is `Ready`, it generates one through
the same M6 inference path and caches it. Otherwise a dismissible dialog
explains the failure and offers "Compartilhar sem resumo"; it also offers
"Baixar modelo" when the model is absent or failed, but never starts a
download on its own. Normal sharing never touches AI.

Share text (built by a pure, JVM-tested `ShareTextBuilder`, all words from
string resources):

1. Normal: the article title (or "Sem título") on one line, then the
   sanitized source URL.
2. AI: the summary, a blank line, then the sanitized source URL. **No
   "generated by AI" marker is included in the shared text.** This is an
   explicit override of the rule that AI output be presented as generated
   content: the on-screen "Resumo gerado por IA" label remains, but a
   recipient of the shared text sees only the summary and the URL.

Share actions are hidden when the feed link is not a valid `http(s)` URL.

**Alternatives considered (Sharesheet):**

1. `ShareCompat.IntentBuilder` (androidx.core, already on the classpath) —
   fluent API with subject/recipient helpers we do not need; identical
   Sharesheet and behavior. Plain intent is more transparent.
2. A custom Compose share sheet (copy link, etc.) — more control but a
   substantial UI and test surface for no MVP requirement.

**Alternatives considered (share UI):** two separate inline buttons (more
visible, but consumes reading space and the AI icon is ambiguous); one
share button with only normal sharing (fails the two-explicit-actions
requirement).

**Alternatives considered (AI reuse):**

1. Persist summaries in the `articles` table with a v3 migration — instant AI
   sharing across sessions, but schema, migration and test cost for little
   MVP benefit; article content is immutable, so staleness is not a concern.
2. Always regenerate — consistent, but slow and redundant when a summary is
   already on screen. Reuse in memory is the smallest change that avoids it.

**Alternatives considered (fallback):** show an error only (extra manual
step); silently downgrade to normal share (confusing — the user asked for an
AI summary). A dialog with explicit choices keeps the article and gives a
one-tap working path.

**Rationale:** The chooser, reuse, and fallback choices follow the project's
"smallest useful thing" rule and keep the M6 boundary intact: the app never
sends article text anywhere, and sharing works even when the model is absent.
The AI label override was made deliberately by the user after the conflict
with the "present as generated content" constraint was explained; it is
recorded here rather than treated as an accident.

**Consequences:** A summary generated on the article screen is reused even if
the model state later changes. Closing and reopening the article loses it, so
AI sharing then requires generation (and therefore the model). Shared AI text
has no generated marker; the source screen still labels it. Real share
targets and native inference were verified on a physical device on
2026-11-19 (see `ROADMAP.md`).

## 2026-11-19 — Links open in the external browser

**Decision:** Both the inline links in article content and the "Abrir
original" action use Compose's `LocalUriHandler` (the platform `ACTION_VIEW`
intent). `HttpUrlValidator` allows only absolute `http`/`https` URLs with a
host before any URL is opened or rendered as an image.

**Alternatives considered:** Custom Tabs (`androidx.browser`) keeps the user
closer to the app but adds a dependency; an in-app `WebView` is the heaviest
option and blurs the distinction between RSS content and a fetched publisher
page.

**Rationale:** External browser is predictable, needs no new dependency, and
matches the user's choice.

**Consequences:** Following a link leaves the app. Unsafe schemes become
plain, non-clickable text, so embedded instructions in feed content cannot
trigger navigation. A missing browser is swallowed rather than crashing the
screen: a guarded `UriHandler` is provided around the detail content, so
inline links and the "Abrir original" button share the same behavior.

## 2026-11-19 — Milestone 8: local data, offline policy, and accessibility verification

Four decisions were confirmed before M8 implementation.

### App data is never backed up

**Decision:** `android:allowBackup="false"`; the `fullBackupContent` and
`dataExtractionRules` attributes and their XML files are removed. Neither the
feeds/articles database nor any other app data leaves the device through
Android Auto Backup or device-to-device transfer.

**Alternatives considered:**

1. Keep `allowBackup="true"` with rules excluding only `filesDir` (the M6
   state) — gives automatic restore, but uploads the local-only feed and
   article database to the user's cloud account, contradicting the stated
   constraint that feeds and articles stay local.
2. Keep platform backup but add rules excluding the database as well — more
   configuration, same final behavior as disabling backup, with rules that
   must be kept in sync with the schema.

**Rationale:** "Keep feeds and articles local; no account or cloud sync" is a
product constraint. Since the app has no account or server-side restore,
backup offers no recovery path the user controls. This supersedes the M6
choice to exclude only the model from backup.

**Consequences:** App data is lost if the app is uninstalled or its data is
cleared. This is recorded in `LIMITATIONS.md`. The model was already excluded
from backup; that exclusion is now redundant and removed with the rules.

### Offline behavior relies on typed errors, not connectivity state

**Decision:** No `ACCESS_NETWORK_STATE` permission and no offline banner or
connectivity observer are added. Reading from stored data keeps working
offline; any operation that needs the network reports a typed, localized error
(`FeedFetchResult.Network`/`Timeout` mapped to `error_network`/`error_timeout`,
the partial-failure banner, and the feed-form submit error).

**Alternatives considered:**

1. Add a `ConnectivityManager` observer and a global offline state/banner —
   clearer proactive feedback, but a new permission, state plumbing in every
   screen, and more tests for a requirement already met reactively.
2. Auto-retry queued refreshes when connectivity returns — battery and
   complexity cost, and a background trigger is explicitly deferred.

**Rationale:** M8's acceptance criterion is that core flows work offline
except refresh, which the existing storage-backed reading path already
satisfies. The smallest change that verifies and documents this is preferred.

**Consequences:** There is no proactive "you are offline" message; the user
sees an error only when they attempt a network operation. Offline reading and
image behavior are documented in `LIMITATIONS.md`.

### Accessibility verification: fixes plus JVM Compose tests

**Decision:** Fix the concrete semantics gaps found in the M8 audit (named
loading indicators, refreshing state, read/unread state, share-menu expanded
state, feed-row button role) and add Robolectric-based Compose UI tests that
assert accessible names and key UI states. Compose test dependencies move to
`testImplementation` so the suite runs with `:app:testDebugUnitTest`.

**Alternatives considered:**

1. Fixes plus a documented manual/static audit only — smallest change, but no
   automated regression guard for semantics.
2. Instrumented `androidTest` Compose tests — closest to real TalkBack, but no
   device was available to the agent, so the suite could not be verified here.

**Rationale:** The roadmap's testing strategy calls for Compose/UI tests, and
"accessibility basics are checked" needs repeatable evidence. Robolectric
Compose tests provide deterministic coverage without hardware; manual device
checks are supplied by the user and recorded separately.

**Consequences:** New strings are added to `strings.xml` (pt-BR). The test rule
setup is validated with a smoke test before the full suite is written.

### Manual device checks

**Decision:** The user runs the M8 manual checklist (dark theme, font scaling,
TalkBack focus/announcements, airplane mode, network interruption, real feeds,
share targets) because no emulator or device is available to the agent.
Findings are fed back into fixes and `LIMITATIONS.md`.

**Rationale:** Several acceptance items (on-device responsiveness, real share
targets, TalkBack) cannot be proven by JVM tests.

**Consequences:** Any check the user reports as unrun or failing stays listed
as a limitation; nothing is claimed as verified without an actual result.

## 2026-11-19 — Feedbil launcher icon replaces the template placeholder

**Decision:** Replace the default Android Studio launcher icon with the
supplied Feedbil logo as a **mark-only adaptive icon**: a solid `#131313`
background and the white "f + RSS waves" mark scaled into the 66 dp
adaptive safe zone of the 108 dp canvas. The "Feedbil" wordmark is omitted
from the artwork. The same white-on-transparent PNG serves as the
foreground and the Android 13 themed (monochrome) layer. Density-specific
legacy fallback icons are regenerated from the same mark. The original
`logo.png` is not kept in the repository after generation.

**Alternatives considered:**

1. Put the full PNG (mark + wordmark) into the adaptive foreground. Faithful
   to the source artwork, but a launcher's circle/squircle mask clips the
   wordmark, and fitting the whole tile into the safe zone makes the mark
   small. The launcher already draws the app label below the icon.
2. Ship legacy PNG icons only, with no adaptive layers. Simplest, but
   ignores modern launcher shaping and the themed-icon API; with `minSdk`
   26 there is no device reason to drop adaptive icons.
3. Trace the raster mark into a vector drawable. Cleaner at any density,
   but the source is raster and tracing adds effort and fidelity risk for
   a one-off icon with no measurable benefit at the supported densities.

**Rationale:** The safe zone prevents clipping across launcher shapes, the
solid black background matches the supplied logo and the always-dark OLED
theme, and omitting the wordmark avoids duplicating the launcher label.
No new dependency, permission, or app-code change is needed. On Android 12+
the system splash screen reuses the launcher icon automatically, so no
separate splash asset is introduced.

**Consequences:** `mipmap-anydpi-v26` still supplies the adaptive icon for
both `ic_launcher` and `ic_launcher_round`; the template WebP fallbacks and
template vector foreground were removed. Visual rendering by a launcher
and the splash screen must be confirmed on a device by the user; the build,
resource packaging, and unit tests can only prove the resources are valid.

## 2026-11-19 — GitHub Releases distribution with per-commit builds

**Decision:** Publish a signed release APK to GitHub Releases on every push
to `main` using `.github/workflows/release.yml`. Each run creates a new
prerelease tagged `build-<run number>` with an attached
`feedbil-<run number>.apk`. CI injects `versionCode = <run number>` and
`versionName = 1.0.<run number>` through Gradle properties; local builds
keep `1` / `1.0`. Unit tests must pass before publishing. The signing
keystore (base64) and its passwords live in repository Actions secrets and
are decoded into `$RUNNER_TEMP` for the build; no key is committed. Runs
are queued rather than cancelled so every commit produces a release.

**Alternatives considered (cadence):**

1. One rolling "latest" release whose APK asset is replaced on every push
   — less noise, but the version never changes, so Android update checks
   and release-based updaters cannot detect a new build.
2. Tag-triggered releases only — deliberate, named versions, but does not
   satisfy "update on every commit".
3. New prerelease per push with the run number in the tag (chosen).

**Alternatives considered (signing key):**

1. Commit the keystore — simplest and reproducible for sideloading, but
   anyone could sign apps with the project's identity.
2. Generate a fresh key each run — no secrets, but users would have to
   uninstall before every update because the signature changes.
3. Actions secrets (chosen) — key stays out of git; requires an offline
   backup because losing it breaks the update path.

**Alternatives considered (versioning):**

1. Keep `1.0` / versionCode 1 fixed — no build-script change, but every
   build looks identical to Android.
2. Inject from the Actions run number (chosen) — monotonic versionCode
   with no source commit needed, so the workflow cannot create a commit
   loop.

**Rationale:** The app is local-only and has no Play presence, so a signed
APK attached to a GitHub Release is the smallest usable distribution path.
Automated tests gate publication because a failed build must not replace a
working download. Per-run versioning gives users a real update signal
without writing to the repository.

**Consequences:** Releases accumulate over time; pruning is not part of
this decision. The key is self-signed rather than Play-managed. If the
secrets are lost or rotated, users must uninstall before installing a
build with a different signature. Linux CI builds and end-to-end release
creation are unverified until the first workflow run completes.

## 2026-11-20 — Release keystore is PKCS12; CI derives the key password from the store password

**Decision:** Keep the existing release keystore in its generated format. It
starts with the ASN.1 `30 82` bytes, so it is PKCS12 despite the `.jks`
extension. PKCS12 encrypts the private key with the store password and
`keytool` ignores a separate `-keypass`. The workflow therefore passes
`secrets.RELEASE_STORE_PASSWORD` as both `FEEDBIL_RELEASE_STORE_PASSWORD`
and `FEEDBIL_RELEASE_KEY_PASSWORD`; `RELEASE_KEY_PASSWORD` is no longer
read. An inspection step runs `keytool -list` and `keytool -certreq` on the
decoded file before Gradle so a bad password or alias fails with a clear
message.

**Alternatives considered:**

1. Regenerate with `-storetype JKS` and distinct store/key passwords, then
   re-set all four secrets — cleaner separation, but it replaces a key that
   may already be distributed in signed builds and repeats the secret setup.
2. Keep a duplicate `RELEASE_KEY_PASSWORD` secret and align its value with
   the store password — no workflow change, but re-entering a write-only
   secret twice invited whitespace/typo mismatches, which happened twice.
3. Derive the key password from the store-password secret (chosen) — one
   known-good value, no duplicate to keep in sync, and an explicit
   diagnostic step if the assumption stops holding.

**Rationale:** A mismatched key password fails at `:app:packageRelease`
with `Given final block not properly padded`. This was reproduced locally
with a throwaway PKCS12 keystore: the distinct `-keypass` was ignored by
`keytool`, a different `FEEDBIL_RELEASE_KEY_PASSWORD` reproduced the exact
CI error, and setting it to the store password produced a verified signed
APK. Removing the duplicate secret eliminates that failure class.

**Consequences:** CI needs three secrets, not four; an existing
`RELEASE_KEY_PASSWORD` secret is ignored and can be deleted. If the keystore
is ever regenerated as JKS with a distinct key password, the workflow and
this decision must be revisited.

## 2026-11-20 — Keep Kotlin multifile part classes in the release build

**Decision:** Add
`-keep,allowshrinking,allowoptimization class kotlin.**Kt__*` to
`app/src/main/keepRules/rules.keep` and retain the template's
`optimization { enable = true; packageScope = ... }` configuration.
Release R8 optimization stays enabled.

**Context:** The signed GitHub Release APK crashed on launch, while the
Android Studio debug install worked. The retraced stack trace was
`java.lang.IllegalAccessError: Class kotlin.text.m extended by class lj2 is inaccessible`
at `Room.databaseBuilder` in `AppContainer`. The release mapping showed that
R8 had repackaged `kotlin.text.StringsKt__StringNumberConversionsJVMKt` into
the unnamed package (`lj2`) while its package-private superclass
`StringsKt__IndentKt` stayed in `kotlin.text` (`kotlin.text.m`). Kotlin
multifile part classes form inheritance chains, so moving only one of them
breaks verification. Debug has optimization disabled and was unaffected.

**Alternatives considered:**

1. Targeted keep rule (chosen) — pins the names and packages of all Kotlin
   multifile parts while still allowing shrinking and optimization. This is
   a known, effectively free workaround for the same R8 failure seen in
   other apps.
2. Add `-dontrepackage` globally — fixes the whole class of cross-package
   access errors, but slightly increases DEX size because repackaging is
   skipped for every optimized class.
3. Remove `packageScope` — Google recommends not using it once an app
   already enables R8, but doing so brings app and LiteRT code under full
   R8. The LiteRT AAR ships no consumer keep rules, so this risks a new
   native/reflection regression that needs its own device verification.
4. Disable release optimization — guarantees parity with the working debug
   build, but gives up all code and resource shrinking.

**Rationale:** The targeted rule addresses exactly the observed failure
with the smallest change and no new risk to the on-device AI path. The
repackaged class was unused and is removed by shrinking; the part classes
that remain keep their original names and packages, so the inheritance
chain is consistent again.

**Consequences:** Keep rules live in `src/main/keepRules/*.keep` under the
new AGP 9.3+ optimization DSL. A release rebuild succeeds and all 196 JVM
tests pass; the final proof is launching the next signed CI release APK on
a physical device. If a similar `IllegalAccessError` appears for another
package-private chain, switch to `-dontrepackage` (option 2).

## 2026-11-20 — One rolling `latest` release replaces per-commit releases

**Decision:** `.github/workflows/release.yml` now updates a single GitHub
Release tagged `latest` on every push to `main`. The attached APK is always
named `feedbil-latest.apk` and is replaced on each run; no `build-<number>`
tag or release is created. The release is not a prerelease so GitHub marks it
as the latest release. Superseded runs are cancelled rather than queued, so a
slower older commit cannot overwrite a newer APK.

This supersedes the 2026-11-19 "per-commit builds" decision and its
consequence that releases accumulate without pruning.

**Versioning:** `versionCode` and `versionName` are derived from
`git rev-list --count HEAD` (`versionName = 1.0.<count>`). The commit hash is
not used: Android requires an integer `versionCode`, and the user prefers a
plain count. Checkout uses `fetch-depth: 0` so the full history is available.

**Alternatives considered:**

1. Keep a release/tag per push and prune old ones later — still creates tag
   churn, which is the problem being solved.
2. Delete and recreate the release and tag on every run — the tag would point
   at the newest commit, but needs extra `gh`/API calls and briefly leaves no
   download if a step fails.
3. Rolling release with a fixed `1.0` / versionCode 1 — rejected when first
   considered: Android could not detect a new build. A version derived from
   the commit count keeps update detection working without a run number.
4. Commit hash in `versionName` — more precise, but the user does not need it;
   a count is easier to read and compare.
5. Actions run number for the version — monotonic and CI-visible, but tied to
   workflow runs rather than to the commit being built.

**Rationale:** During active development every commit produces a build and
only the newest one is useful. A single predictable download URL avoids
dozens of tags the user has to ignore or clean up. Deriving the version from
the commit keeps it tied to the source rather than to CI history.

**Consequences:** Only the newest snapshot is downloadable; a specific older
build cannot be recovered from Releases. `git rev-list --count HEAD` can
repeat or decrease after a rebase, amended history, or force-push, which
weakens Android's update ordering — a fresh install is then required in the
worst case. The git `latest` tag keeps pointing at the commit that first
created the release; only the release metadata and asset are updated.
Existing `build-*` releases and tags are deleted once as a one-time migration
after the new workflow has produced a verified release; CI does not delete
releases on its own.

## 2026-11-20 — Separate Test and Release workflows

**Decision:** Unit tests run in a new `.github/workflows/test.yml` ("Test") on
every push to any branch and on every pull request. `.github/workflows/release.yml`
no longer runs tests; it builds and publishes only on `main`. A job-level guard
also prevents manual dispatch from a non-`main` ref from publishing under
`latest`.

This supersedes the "automated tests gate publication" rule in the 2026-11-19
GitHub Releases decision.

**Alternatives considered:**

1. Keep the unit-test step in the release workflow as a second gate — the
   smallest change, and it prevents a broken APK from replacing a working
   download, but tests would run twice on every `main` push. Rejected by the
   user in favor of clean separation.
2. Trigger release from the Test workflow's successful completion — gates
   publication without duplication, but needs SHA mapping, permission
   scoping, and special handling for manual dispatch.
3. Require the Test check through branch protection — real enforcement for
   merges, but it is a GitHub repository setting outside this project's files
   and does not stop direct pushes.

**Rationale:** The user wants fast, secret-free feedback on all commits and
pull requests, with release activity confined to `main`. A dedicated workflow
makes that split explicit; duplicating the test run only to re-prove what the
Test workflow already reported was judged not worth it.

**Consequences:** A failing Test check does not block a release for a `main`
push. If enforcement is wanted later, it must be added as a branch-protection
rule requiring the "Test" check. Each `main` push runs the suite once instead
of twice. Pull requests need no signing secrets, so forks are safe.

## 2026-11-20 — Two-step add-feed flow

**Decision:** Adding a feed is now a two-page flow inside the existing
`feedForm` destination: a URL page with the prompt "Qual a url do feed?", a
bottom arrow (Enter also advances), then a name page titled "Adicionar feed"
with the name prefilled from the feed's RSS `<title>`. Verification failures
stay on the URL page and their reason appears directly under the URL input.
Back on the name page returns to the URL page; back on the URL page exits the
flow. Editing a feed keeps the original single screen with both fields. A
successful verification is cached in the ViewModel so saving never fetches a
second time.

**Alternatives considered:**

1. Apply the wizard to editing as well — one consistent form, but renaming
   would require a fetch and would reverse the approved offline-rename rule.
2. Derive the suggested name from the URL host — no data-layer change, but the
   name would be invented instead of supplied by the feed.
3. Separate navigation destinations per step — system back works natively,
   but the parsed items and suggested name cannot travel as route arguments
   without either a shared ViewModel or a second fetch.
4. Let the name-page back arrow exit the flow — fewer states, but loses a
   verified URL the user may want to tweak.

**Rationale:** The request targets the add flow specifically. Keeping the
ViewModel alive across both pages preserves the verification result for the
initial-articles write (M4 decision) with no new dependencies or routes. The
channel title is feed-provided data, so using it as an editable suggestion does
not invent article content; a blank or missing title leaves the field empty
and the existing name validation applies. A shared ViewModel step is the
smallest change that satisfies the requested layout and back behavior.

**Consequences:** `FeedFetchResult.Success` carries an optional title; the
name field is prefilled from that title (trimmed and capped at 80 characters)
but stays editable, and a new URL replaces the suggestion.
`FeedFormViewModel` owns `FeedFormStep` and a `BackHandler` mirrors its
internal back behavior for system back. The URL is verified on "next" rather
than on save, so adding remains impossible offline; edit-mode behavior is
unchanged. New pt-BR strings cover the prompt, arrow label, and saving state.

## 2026-11-21 — Persist AI summaries as an article cache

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

## 2026-11-21 — Stream AI summaries as the model writes them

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
the time*. Superseded by the 2026-11-21 loading-icon decision below: the visible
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

## 2026-11-21 — Render HTML tables and richer block content in articles

**Decision:** The article renderer gains real tables and a few structural HTML
elements. `ArticleContentFormatter` is extended with `ArticleBlock.Heading`,
`ListItem`, `Quote` and `Table` alongside the existing `Paragraph` and `Image`.
The table model is `Table(caption, rows)`, with `Row(cells, isHeader)` and
`Cell(text, isHeader)`; the parser recognises `table`, `thead`, `tbody`, `tfoot`,
`tr`, `th`, `td` and `caption`, keeping `<th>` as a styled header cell and the
same inline formatting and safe-link rules used in paragraphs. In Compose,
tables render as aligned rows and columns with wrapping text and a horizontal
scroll container for wide tables; headings get level-based type, list items get
a bullet or number, and blockquotes get distinct styling. Cells carry semantics
so TalkBack can announce them.

`colspan`/`rowspan` and nested tables are **not** supported in this first
version; such markup renders as ordinary cells, and nested tables are flattened
into cell text. `SummaryInputBuilder` uses a shared `ArticleBlock.plainText()`
so the new blocks' text still reaches on-device summaries.

This implements the "Render HTML tables in article content" item in the
post-MVP proposals section of `ROADMAP.md`.

**Alternatives considered (renderer):**

1. Extend the existing pure-Kotlin formatter and render blocks in Compose
   (chosen) — no new dependency, the security-relevant parser stays on the JVM
   and directly unit-testable, and it is consistent with the M5 decision.
2. A locked-down `WebView` for table HTML — would render `colspan`/`rowspan`
   natively, but reverses the M5 rejection (heavy, memory-hungry, hard to unit
   test), mixes two renderers, and reintroduces a security-config burden.
3. A third-party HTML library (Jsoup or a Compose HTML renderer) — more robust
   on messy markup, but a new dependency carries a real Kotlin-metadata version
   risk in this project and sanitisation would still be ours.

**Alternatives considered (table scope):**

1. Baseline subset (chosen) — structural tags, header cells, inline formatting,
   wrapping, horizontal scroll.
2. Include `colspan`/`rowspan` — full grid occupancy calculation and a custom
   Compose `Layout`. The user chose to defer it as the largest source of
   complexity and test surface.

**Rationale:** Tables currently break because `td`/`th` are not recognised, so
all cell text is collapsed into one paragraph with no structure — the user
reported this from real feeds. The baseline subset fixes the common case with
bounded work; merge-cell support can be added later without changing the block
model's text representation.

**Consequences:** New block types are added to a sealed interface, so every
`when` over `ArticleBlock` must be updated (`ArticleBlocks`,
`SummaryInputBuilder`, tests). Ignoring span attributes means a cell that relies
on them may look misaligned but its text is still shown and never invented.
Wide tables scroll horizontally instead of shrinking text below readability.
Tables are capped at 50 rows and 20 columns per row to bound layout work; images
inside a table are dropped to preserve the grid. Visual layout and TalkBack
behaviour require a manual device check.

## 2026-11-21 — Complete the dark palette as a single source of truth

**Decision:** `FeedbilColorScheme` in `ui/theme/Theme.kt` now sets every color
role used by the app's components explicitly from the palette in `Color.kt`.
The previously undefined container roles now alias the primary pair
(`primaryContainer = #9CD3B3`, `onPrimaryContainer = #073822`), so the feed
list's floating action button, the add-feed arrow and filled `Button`s all use
one accent tone instead of Material 3's purple-tinted dark defaults. Secondary
and tertiary containers, error roles, `outlineVariant`, the surface family used
by dialogs and menus, the inverse snackbar roles and `scrim` are defined as
well, so no component in the app silently picks up a library default. The 12
unused `*Fixed` roles still take library values. `FeedbilTheme` stays
parameterless; a future settings page can swap the scheme or the palette values
in one place without touching any screen.

**Alternatives considered:**

1. Recolor the two buttons in place with `primary`/`onPrimary` — pixel-identical
   to filled buttons, but leaves every container role undefined, so the same
   purple could leak into other components later.
2. Give the container roles a darker tonal green (`#24563E` / `#C6EED4`) —
   tried first. It removed the purple but, as the user observed on a device, the
   FAB and arrow were visibly different from filled buttons. Rejected in favor
   of one accent tone.
3. Override `containerColor`/`contentColor` on the FAB and arrow in their
   screens — same visible result, but the color choice would be duplicated in
   two screens and future configuration would have to touch screens too.
4. Introduce a palette data class and a `FeedbilTheme(accent = ...)` parameter
   now — ready for settings immediately, but adds API and indirection with no
   consumer until a settings page exists. Deferred: the `ColorScheme` is
   already the single source of truth.

**Rationale:** The user reported the two bottom buttons as purple while the
rest of the app is green. Material 3 fills unset roles with its purple-tinted
dark defaults (`FilledButtonTokens` uses `Primary`, while
`FabPrimaryContainerTokens` uses `PrimaryContainer`), so the fix belongs in the
theme, not in the screens. Completing the palette removed the purple; aligning
the container pair to the primary pair makes the two role families identical,
which is what the user asked for after the device check.

**Consequences:** The `primary`/`primaryContainer` tonal distinction is
intentionally flattened: any future component reading a container role gets the
same mint with 7.75:1 foreground contrast. Colored UI still follows
`MaterialTheme.colorScheme` exclusively, so future configuration is a scheme
swap inside `FeedbilTheme`. A theme test locks in both the explicit roles and
the equality of the two pairs. The accent is still fixed in code; there is no
in-app color setting yet, and manual device verification of the final match is
pending.

## 2026-11-21 — Sparkles icon is the only summary action

**Decision:** The full-width generate/"Tentar novamente" button is removed. The
article's metadata area is a row: "Publicado em …" and "Por …" stay stacked on
the left, with a right-aligned, icon-only sparkles button (`IconButton`) on the
right. Its accessible name follows the next action — "Gerar resumo com IA",
"Mostrar resumo com IA" or "Ocultar resumo com IA".

A cached summary starts **hidden**; the icon toggles its visibility. It never
regenerates: the fixed model would return the same text, so regeneration has no
value. Without a summary, the icon generates when the model is ready, or opens a
confirmation popup when it is absent or failed. The popup has "Baixar modelo"
and "Cancelar"; "Cancelar" dismisses it, or aborts an in-flight download when
shown during progress. Dismissing the popup by back or outside tap has the same
effect while downloading, so a large download is never left running without
visible progress. The download closes the popup on success and leaves it open
with the error text on failure. Download progress therefore lives in the
popup only; the summary card keeps the "Resumo gerado por IA" label, the text
(including the streaming draft) and inline generation status/errors, and is not
rendered at all when there is nothing to show.

This supersedes the regenerate-button and "a cached summary is shown
immediately" parts of the 2026-11-21 cached-summary decision. It leaves the
streaming contract, the cache write and AI-share reuse intact: AI sharing still
reuses a cached summary even when it is hidden on screen, and a share-triggered
generation reveals the text through the same `generateSummary()` path.

**Alternatives considered (cached summary):**

1. Toggle show/hide, no regeneration (chosen) — one icon, no redundant
   inference, and the user can collapse a long summary.
2. Keep the icon tappable as a no-op when a summary exists — a dead control with
   a misleading accessible name.
3. Keep "Tentar novamente" as a separate action — contradicts the stated
   rationale (same model, same summary) and keeps the button being removed.

**Alternatives considered (icon asset):**

1. Local vector drawable `ic_summary_sparkles.xml` (chosen) — `material-icons-core`
   is the only icon dependency and has no sparkles glyph; a small vector adds no
   dependency and renders the exact requested shape with theme tinting.
2. Add `material-icons-extended` for `Icons.Filled.AutoAwesome` — canonical
   glyph, but a new dependency for one icon with Kotlin-metadata upgrade risk,
   which this project has repeatedly pinned around.
3. Reuse `Icons.Filled.Star` — no dependency, but not the requested sparkles.

**Alternatives considered (download UI):**

1. Keep the card's download button and only move the generate button — leaves
   two summary entry points and reloads the card with status the user did not
   ask for.
2. Icon opens a confirm/cancel popup (chosen) — one entry point, explicit user
   consent for a ~2.6 GB download, and progress/error feedback while it runs.
3. Icon starts the download immediately — fewer taps, but no consent step for a
   large download; rejected by the user.

**Rationale:** The user asked for the AI action to sit at the end of the
metadata line as a sparkles icon and for the retry/regenerate button to go away.
Hiding the cached summary until requested makes the icon useful even after a
summary exists, and the popup keeps the download path explicit without a second
visible button.

**Consequences:** Opening an article no longer displays a stored summary until
the icon is tapped; this is a deliberate reversal of the earlier "shown
immediately" behavior. `ArticleDetailUiState` gains `summaryVisible` and
`showModelDownloadDialog`, and `downloadJob` is held so Cancel can abort the
download. Cached text stays in Room and is still shared through AI sharing. The
"No regeneration" rule lives in the ViewModel as well as the UI, so a stale
callback cannot trigger inference on a stored summary. Manual device
verification of the icon alignment, popup layout and TalkBack announcements is
pending.

## 2026-11-21 — Loading icon replaces the generating status text

**Decision:** While a summary is generating, the summary action button shows a
small `CircularProgressIndicator` instead of the sparkles icon; the button stays
disabled. The "Gerando resumo…" text and its spinner are removed from the summary
card, and the card is not rendered at all until there is draft/final text or an
error to show — an empty rounded box is never shown while waiting for the first
token. The `ai_summary_generating` string is deleted; a new `ai_summary_loading`
string ("Gerando resumo") is used only as the icon button's accessible name, so
the loading state is still exposed to TalkBack when the control is focused. The
spinner's own progress semantics are cleared to keep that one labelled node.

**Alternatives considered (loading status):**

1. A dedicated accessible label string (chosen) — the visible text disappears as
   requested, while screen-reader users keep a loading status on the button they
   focus, honoring the streaming decision's rejection of a live region.
2. Reuse `ai_summary_action_generate` as the label — deletes the old string with
   no replacement, but TalkBack would say "Gerar resumo com IA" for a disabled
   button that is already generating. Rejected as misleading.
3. No accessible name on the spinner — full deletion, but screen-reader users
   would get no generation feedback at all. Rejected as an accessibility
   regression.

**Rationale:** The user asked for generation progress to be shown by swapping
the AI icon for the loading indicator, making the separate status row redundant.
The accessible name is kept because the earlier decision explicitly rejected a
live region for streamed tokens and kept one status to expose to screen readers.
A changing label on a non-live node is not an automatic TalkBack announcement,
so on-device focus behavior remains a verification item.

**Consequences:** No ViewModel, state, cache, or inference behavior changes —
only `ArticleDetailScreen`, one string resource and the screen's Compose tests.
The streaming draft and its "Resumo gerado por IA" label are unchanged. Manual
device verification of the spinner icon and TalkBack behavior is pending.

## 2026-11-21 — Group the article list by date with sticky headers and cards

**Decision:** The combined article list is rendered as day sections. A pure
helper in `ui/common/ArticleDateGroups.kt` buckets the already date-ordered
`List<ArticleListItem>` by local calendar date and returns a label type
(`Today`, `Yesterday`, `Weekday(DayOfWeek)`). `ArticleListScreen` maps that
type to pt-BR string resources and renders each section as a sticky header
above a rounded `surfaceContainerLow` card with that day's rows. "Hoje" and
"Ontem" cover the first two days, older days use short weekday names
("Segunda"…"Domingo"), and dates after "now" are clamped to today.

**Alternatives considered (placement):**

1. Pure UI helper over the repository's ordered flow (chosen) — no ViewModel,
   DAO, or schema change; deterministic JVM tests; consistent with the existing
   `ArticleDateFormatter`.
2. Expose grouped state from `ArticleListViewModel` — would change
   `ArticleListUiState` and its tests without changing behavior.
3. Group in Room — the query is already sorted and labels are a presentation
   concern, so this would add SQL complexity for no benefit.

**Alternatives considered (labels):** short weekday names (chosen, per the
user) matching the requested example; three-letter abbreviations (less natural
in pt-BR); full names like "Segunda-feira" (too long for a section header).

**Alternatives considered (layout):** sticky header plus a rounded card per
day (chosen, per the user) is closest to the requested Nubank style; sticky
headers only would keep the existing flat rows/dividers with a much smaller
diff but no card look; cards with non-sticky headers are simpler but lose the
pinned day context while scrolling.

**Alternatives considered (row subtitle):** keep the full feed/date string
(chosen, per the user), preserving the hour and existing behavior; drop the
date and show only the feed name, which is cleaner but silently removes
information already on screen.

**Rationale:** The request is purely a presentation change. Deriving groups
from the existing flow keeps storage and state untouched and makes the date
rules testable on the JVM without Android resources. The 7-day retention rule
means at most about seven sections, with each weekday appearing at most once,
so short weekday labels stay unambiguous.

**Consequences:** `stickyHeader` is a stable member of `LazyListScope` in the
resolved Compose version, so no dependency or opt-in was added.
`ArticleListScreen` gains optional `now`/`zoneId` parameters as a test seam
(defaulting to the current instant and device zone), matching
`formatDateTime`. A day's rows are composed together in one card, so the list
is lazy per group rather than per row. Because labels are computed during
composition, an app left open across local midnight keeps the old labels until
the list recomposes (for example after a refresh). New pt-BR strings cover
"Hoje", "Ontem" and the seven weekdays. Visual pinning and card appearance need
a manual device check; JVM tests cover the grouping rules and the displayed
headers.

## 2026-11-21 — Separate share prompt, streaming preview, and confirmation

**Decision:** There are now two on-device summary prompts. `buildForReading()`
keeps the existing ≤3-sentence summary shown on the article and cached in Room.
`buildForSharing()` asks for **one short, direct sentence of at most 15 words**
in pt-BR and runs with a **40-token** output cap (reading stays at 200).
`SummaryInput.maxOutputTokens` carries the cap into `ConversationConfig`.

AI sharing no longer reuses the reading summary. `shareWithAi()` generates a
separate short summary with the share prompt. Its result is kept only in the
article screen's memory (no Room column, no migration). The "Compartilhar com
resumo de IA" dropdown item has a right-aligned sparkles icon that becomes a
loading indicator while inference starts. The first streamed token opens a
read-only preview popup containing the exact text that will be sent
(`ShareTextBuilder.build`, i.e. short summary, blank line, source URL). The
"Compartilhar" button stays disabled until generation succeeds, then opens the
system chooser; "Cancelar" aborts generation. Normal sharing still opens the
chooser immediately with title + URL and never runs inference. A failed share
generation closes the preview and uses the existing fallback dialog.

This supersedes the M7 and 2026-11-21 "AI sharing reuses a cached summary"
parts of earlier decisions, including reuse of a hidden cached summary and the
share-triggered `generateSummary()` path.

**Alternatives considered (prompt/length):**

1. One shared prompt, then trim its text for sharing (smallest diff) — rejected:
   the user explicitly asked for two prompts, and truncating generated text can
   cut a sentence mid-thought.
2. Two sentences / ≤25 words — clearer but not as "straight to the point" as
   requested; 15 words with a 40-token cap was chosen.
3. Instruction only, no token cap — the prompt asks for 15 words but the model
   could still ramble within the old 200-token budget; a per-input cap makes the
   output contract enforceable.

**Alternatives considered (share summary lifecycle):**

1. Persist the share summary in a new Room column with a v3→v4 migration —
   keeps offline sharing on a reopened article, but adds a schema, migration and
   storage tests for a second cache. Rejected by the user.
2. Generate both summaries whenever the reading summary is generated — sharing
   is instant, but every reading action pays a second full inference on a ~2.59 GB
   model. Rejected.
3. Memory-only, generated on demand (chosen) — no schema change and no extra
   inference unless the user actually shares; the first share on a reopened
   article needs the model again.

**Alternatives considered (preview):**

1. Show a preview for both share actions — more consistent, but the user asked
   for it only on the AI path; normal share stays one tap.
2. Open the chooser immediately and show a separate informational popup — two
   surfaces for the same action and no confirmation step.
3. Editable preview — rejected; the user wants a read-only preview of the exact
   text that will be sent.

**Rationale:** The user wants shared text to be much shorter than the reading
summary, with two distinct prompts. Streaming the short summary into a
confirmation popup gives the same writing-feedback pattern as the reading card
and guarantees only finished text is sent, while a dedicated trailing icon on
the menu item explains the delay before the popup appears.

**Consequences:** `ArticleDetailUiState` gains `shareDraft`, `shareSummary`,
`shareLoading` and `showSharePreview`; a `shareJob` is held so Cancel and normal
share can abort inference, and a `shareGeneration` counter discards results from
a cancelled or superseded run. The chooser collector remains a one-shot RESUMED-only
flow, so a generation finishing in the background still cannot start an
activity. A cached reading summary no longer makes AI sharing work offline.
Manual device verification of the menu icon, streaming cadence, popup layout and
TalkBack behavior is pending.

## 2026-11-21 — Podcast playback: engine, chapters, and position (approved plan)

**Decision:** Add a simple podcast player for articles whose feed supplies an
`audio/*` enclosure. The approved shape is:

1. **Playback:** Media3 `ExoPlayer` hosted in a `MediaSessionService` foreground
   service. Playback continues with the screen off or the app backgrounded, and
   notification/lock-screen controls go through the media session. The manifest
   declares `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, the
   service uses `foregroundServiceType="mediaPlayback"`, and a notification
   channel is created. Media3 dependencies are added and their version pinned
   only after verifying it compiles with the current toolchain.
2. **UI scope:** Play/pause, progress, and a tappable chapter list live on the
   article detail screen; system controls come from the media session. A global
   in-app mini-player and a full-screen player are deferred.
3. **Chapter sources, in precedence order:** (a) inline `psc:chapters`
   (Podlove Simple Chapters) parsed from the raw feed XML; (b) timestamps such as
   `00:03:35` parsed from the already-stored description/content HTML; (c)
   Podcast Index `podcast:chapters` JSON, fetched only when the first two yield
   nothing. This order was chosen because (a) and (b) need no extra request,
   while (c) costs an extra GET and JSON parsing. Both psc and Podcast Index are
   widely accepted by podcast apps; psc is the older, more established inline
   format, while Podcast Index is newer and richer.
4. **Fetching:** `FeedFetcher` downloads the XML once and hands the string to
   rssparser's `parse(String)` (the API exists in the pinned 6.1.2), so the same
   bytes can also be scanned for psc chapters and the `podcast:chapters` URL
   without a second request. The optional JSON fetch uses the shared OkHttp
   client on the IO dispatcher.
5. **Storage:** schema v4 adds two tables — `chapters` (per article: start ms,
   title, source) and `playback_positions` (per article: position ms, updated at,
   cascade-deleted with the article). A position lives in its own table because
   `ArticleDao.observeAllWithFeed()` observes `articles`; writing a position
   column there would invalidate and recompose the whole list.
6. **Position writes:** the UI progress tick reads `player.currentPosition` in
   memory once per second without touching storage. The database is written only
   on pause, seek/chapter jump, playback end, app backgrounding, and a ~30 s
   throttle while playing as a guard against process death. No per-second writes.
7. **Audio:** stream from the enclosure URL. No download, no on-device cache, no
   offline audio — this keeps the existing "no complex offline media handling"
   out-of-scope rule.

**Alternatives considered (engine):** in-app-only Media3 (no foreground service
or new permissions, but unreliable with the screen off and no lock-screen
controls); plain `MediaPlayer` plus a hand-written notification (fewer
dependencies, but audio focus, buffering, and state handling must be
reimplemented). Foreground Media3 was chosen because long-form audio is the
core of a podcast and background play is expected.

**Alternatives considered (chapters):** description timestamps only (no real
psc support); always fetching and merging Podcast Index JSON with psc (more
complete but duplicate requests, since this feed publishes the same list in
both places); storing chapters as a JSON column on `articles` (fewer tables but
less honest and harder to test). Precedence-based extraction with a `chapters`
table was chosen.

**Alternatives considered (position):** a `lastPositionMs` column on `articles`
(simpler migration, but re-emits the observed article list on every write);
per-second writes (trivial to implement, but needless disk I/O). A separate
cascading table plus event-driven/coarse writes was chosen.

**Rationale:** Each choice is the smallest option that still delivers the
requested behavior: background play with system controls, all three chapter
formats seen in the example feed, and a saved position that does not churn the
UI. Feed-provided audio URLs and chapter titles are untrusted: only absolute
`http(s)` enclosure URLs are played, chapter titles are sanitized before
rendering, and chapter lists are size-capped.

**Consequences:** this supersedes the M8 "only INTERNET is declared" permission
statement — the two foreground-service permissions become the first additional
ones. The M4 cleartext-`http` decision still applies to feed and audio requests.
Media playback is a new dependency family; storage, parsing, and UI work are
split into separate milestones so each stays buildable and testable. Manual
verification of real streaming, notification controls, and position restore on
a physical device remains to be done by the user.

## 2026-11-21 — Chapter extraction: fetch path, refresh, and JSON parser

Three follow-up choices for podcast Step 2 (chapter extraction), approved by the
user after the storage milestone:

1. **One fetch per feed.** `FeedFetcher` downloads the feed XML once with the
   shared OkHttp client, passes the string to rssparser's `parse(String)` for the
   typed items, and extracts psc chapters and the `podcast:chapters` URL from the
   same bytes. This changes the injected function from `getRssChannel(url)` to
   raw-XML download, so HTTP status/timeout/network failures must be mapped to
   the existing typed `FeedFetchResult` values in our own code. Rejected: a
   second GET for chapters (doubles requests) and an OkHttp interceptor
   side-channel (hidden coupling, hard to test).
2. **Chapters are refreshed on every feed refresh, including for articles
   already stored.** This deliberately does not follow the "stored article
   content is immutable" rule: chapters are feed-provided navigation metadata,
   and some publishers add or correct them after publishing an episode. The
   chosen precedence (psc → description timestamps → Podcast Index JSON) is
   re-evaluated per refresh and the article's chapter rows are replaced.
   Rejected: writing chapters only for newly inserted articles, which would
   never pick up later chapter data.
3. **Podcast Index JSON is parsed with `org.json`** from the Android platform,
   with no new dependency. It is available under Robolectric for JVM tests.
   Rejected: adding `kotlinx-serialization-json` and pinning another version to
   the Kotlin 2.2 toolchain for a small, flat JSON shape.

**Consequences:** `FeedFetchResult.Success` carries chapter drafts along with
the parsed items (drafts have no local article id until insert). HTTP error
mapping moves out of rssparser for the feed request, so its existing typed
result categories must be preserved by tests. Chapter titles and JSON fields
remain untrusted input: titles are bounded and sanitized, the JSON endpoint is
fetched with the shared client's timeouts, and list sizes are capped.

## 2026-11-21 — Podcast step 3: audio URL storage and Media3 engine

**Decision:** Two changes make playback possible without a user-visible UI yet.

1. **Audio enclosure URL in storage.** Article rows gain a nullable `audioUrl`
   column (schema v5, hand-written `MIGRATION_4_5`, exported `5.json`). It is
   mapped from `RssItem.audio`, falling back to `rawEnclosure` only when its
   declared type starts with `audio/`, and every candidate passes through
   `HttpUrlValidator`; invalid or absent audio becomes `null`. Because existing
   rows are never overwritten on refresh, `ArticleRepository.store()` now also
   updates `audioUrl` (and chapters) for rows that already exist, using a
   null-safe `IS NOT` comparison so a no-op refresh does not re-emit the
   observed article list.
2. **Media3 1.11.1** (`media3-exoplayer`, `media3-session`) is the playback
   stack. It is the current stable Media3 line and already builds with Kotlin
   2.2, matching the pinned toolchain; 1.12.x is beta and was rejected.
   `kotlinx-coroutines-guava` is added at the existing coroutines version
   (1.11.0) solely to `await()` MediaController's `ListenableFuture`.
   ExoPlayer uses its own `DefaultHttpDataSource` with `FeedHttp.USER_AGENT`
   and the same 10 s/15 s timeouts; the OkHttp datasource module was rejected
   to avoid coupling to the OkHttp 5.x API.

A `PodcastPlaybackService : MediaSessionService` hosts one ExoPlayer and
publishes a media session with a pt-BR notification channel and a white play
small icon. The manifest now declares `FOREGROUND_SERVICE` and
`FOREGROUND_SERVICE_MEDIA_PLAYBACK` (the first permissions beyond `INTERNET`,
superseding the M8 statement) and a non-exported service with
`foregroundServiceType="mediaPlayback"`. A process-level `PlaybackController`
in `AppContainer` builds the `MediaController` lazily on first use so launching
the app does not start the service.

**Alternatives considered:** column-only without backfill (every existing
episode would stay unplayable); a separate audio table (no current consumer);
reusing the OkHttp datasource (extra module and version coupling); building the
controller eagerly at startup (service created on every launch); Media3 1.12
beta (unstable).

**Rationale:** The audio URL is feed-provided data that belongs on the article,
and the backfill is the same metadata-refresh rule already approved for
chapters. Media3 is the supported way to get background playback and standard
media controls; the chosen pins avoid the Kotlin-metadata and preview-version
problems documented for other dependencies.

**Consequences:** Audio streams are never stored or cached by the app; playback
requires a network connection. The service and permissions exist but no screen
can start playback until step 4, so there is nothing to verify on a device in
this milestone. Notification controls, audio focus, and lock-screen behavior
must be checked manually then; JVM tests cover storage, mapping, and the
migration only. `POST_NOTIFICATIONS` is not requested — media foreground-service
notifications are expected to be exempt, which still needs device confirmation.

## 2026-11-21 — Podcast step 4: player UI choices

Approved by the user before implementing the article-screen player:

1. **Bottom mini-player bar** on the article detail screen: the current chapter
   title above a progress bar, play/pause on the right, and a "Capítulos" action
   opening a sheet of clickable chapter rows. No full-screen player or global
   mini-player yet.
2. **Inline timestamps are clickable** in the rendered feed content, but only
   for articles with `audioUrl != null`. The pure `ArticleContentFormatter`
   takes a `timestampsClickable` flag supplied by the screen; it never decides
   what a podcast is. Text articles keep their timestamps as plain text.
3. **Resume affordance:** a "Continuar de onde parou" button appears when a
   saved offset exists; tapping it (or the main play button) starts from that
   offset. Playback never starts automatically on open.
4. **Shared player state:** `PlaybackController` publishes one
   `StateFlow<PlaybackSnapshot>` from a single `Player.Listener` plus a 1-second
   in-memory ticker. The ViewModel depends on a small `PodcastPlayer` interface
   so it can be tested with a fake. Position is written on pause, seek, end,
   `ON_STOP`, and a 30-second throttle — never every second.

**Alternatives considered:** a card above the article content and a full-screen
player (both heavier than the requested bar); chapter rows only without inline
timestamp clicks (the user explicitly asked for both); auto-resume on open
(rejected as surprising); a listener attached per screen (duplicated state and
tickers).

**Rationale:** The bar keeps controls reachable without covering the article;
gating timestamp links on the audio URL prevents non-podcast text from showing
false chapter affordances; the shared state and interface keep future screens
and tests simple.

**Consequences:** The player UI adds no new permissions or dependencies.
Notification controls, streaming, audio focus, resume, and TalkBack still need
a device check by the user; JVM tests cover state mapping, actions, and
accessible names only.

## 2026-11-21 — Player enhancements after device testing

Approved after the user tested step 4 on a device:

1. **No "Continuar de onde parou" chip.** A saved offset is applied silently by
   `load()` when the article opens; the play button resumes it. When an episode
   reaches `STATE_ENDED`, its stored position is written as `0` so the next open
   starts from the beginning.
2. **Prepare on open.** As soon as a podcast article loads, the ViewModel calls
   `PodcastPlayer.load(...)` — `setMediaItem(item, savedOffset)` + `prepare()`
   without `play()`. `PlaybackSnapshot.isLoading` covers the interval until
   `STATE_READY`, during which the mini-player shows a labelled spinner instead
   of the play button; duration and position then come from the real player.
   The user accepted that this replaces the shared player's item and therefore
   stops a different episode that was playing. A separate probe player was
   considered and rejected for now as unnecessary complexity. The idle
   notification is hidden via `SHOW_NOTIFICATION_FOR_IDLE_PLAYER_NEVER` so
   preparing alone produces no notification.
3. **Scrubbable progress.** A Material3 `Slider` replaces the read-only bar.
   The dragged value is local preview state; a single `seekTo` is issued in
   `onValueChangeFinished`, avoiding a seek storm and fighting the 1-second
   ticker. It is disabled until the real duration is known.

**Alternatives considered:** a second short-lived probe player to read metadata
without interrupting playback (more complex); `MediaMetadataRetriever` on the
URL (less reliable for remote MP3 duration); seeking continuously during the
drag (many range requests); keeping the resume chip (rejected by the user).

**Rationale:** These are small, user-requested refinements to an already working
player; the simple single-player preparation keeps the design honest about
there being one audio output.

**Consequences:** Opening a podcast article now performs a partial network read
even if playback never starts (still stream-only, no cache). Switching articles
stops the previous episode. Both need confirmation on a device; the JVM tests
cover load/resume/end/scrub state mapping and Compose semantics only.

## 2026-11-21 — Player affordances after the second device review

Two visual refinements approved after the user tested the enhancements:

1. **Inline timestamps look tappable.** `ArticleText` applies the theme primary
   colour **and an underline** to ranges carrying the timestamp annotation.
   Colour alone was rejected because it would be the only signal that the text
   is interactive. The pure formatter still only adds the annotation; the
   styling is applied at render time where the theme is available.
2. **Simple thin progress bar.** The existing Material3 Slider stays mounted
   (so gestures and semantics are never interrupted) but its track slot always
   renders the original `LinearProgressIndicator`: a primary played portion over
   a surfaceVariant remainder, 4.dp, with no visible thumb. The thumb slot is a
   1.dp spacer. An earlier version grew the bar and revealed a thumb on press;
   the user removed that as unnecessary once they saw it on a device.

**Alternatives considered:** a colour-only timestamp style; a background chip
inside sentences; swapping to a separate thin bar and slider composable (would
break an in-progress drag when the composable is replaced); a fully custom
canvas scrubber (more code and custom semantics).

**Rationale:** Both changes are purely presentational refinements to a player
the user already approved; they keep behaviour and accessibility intact.

## 2026-11-22 - Filter articles by feed

**Decision:** The combined article list can be narrowed to one feed. A
hamburger icon in the article-list top bar opens a filter drawer;
selecting a feed filters the list, and a banner below the top bar offers
a "Mostrar todos" action while a filter is active. The banner uses the
same shared surface as the refresh-failure banner and appears before it.
The filter lives only in
`ArticleListViewModel` memory (session-only). The existing three-dot
"Feeds" menu is unchanged.

Filtering itself is a domain concern: `ArticleFilter` is a sealed interface
in `domain/model` with `All` and `ByFeed(feedId)`; each variant owns a
`matches(ArticleListItem)` rule. The ViewModel keeps the unfiltered
`allArticles`, derives the visible `articles` through one `withFilter`
helper, and auto-clears a filter whose feed was deleted.

**Alternatives considered:**

1. Room query with a feed-id parameter (`observeAllWithFeed(feedId)`):
   filtering in SQL, but each future criterion needs another query or
   `@RawQuery`, and more Room test plumbing for a bounded list.
2. Repository-level filtered Flow: the same database work one layer up,
   with extra indirection for a purely in-memory selection.
3. Modal navigation drawer instead of a dropdown anchored to the icon:
   familiar pattern, but adds back handling and scaffolding for a simple
   list of names. Originally a dropdown; replaced later the same day by the
   user's explicit request — see the drawer entry below.
4. Persisting the filter across restarts: rejected for now; the user
   asked for a session-only filter.

**Rationale:** Retention already caps storage at 100 articles per feed, so
in-memory filtering is cheap and testable as a pure function. A new
criterion (for example, tags) needs one new `ArticleFilter` variant plus
its picker; storage, repositories, and the derivation pipeline stay
untouched. No schema, migration, or DAO change was needed.

**Consequences:** The filter resets when the article-list ViewModel is
recreated (process death or leaving/re-entering the destination). A stale
filter is cleared when its feed disappears. All 385 JVM tests pass and the
debug APK assembles; appearance, drawer behavior and TalkBack still need
the user's device check.

## 2026-11-22 - Feed filter drawer replaces the dropdown

**Decision:** The hamburger opens a Material 3 `ModalNavigationDrawer`
sliding in from the left, instead of the small dropdown. The drawer is a
bare list: "Todos os artigos" first (clears the filter), then one item per
saved feed. Each item shows its unread count as a trailing badge, hidden
when the count is zero; "Todos os artigos" shows the total. Selecting an
item applies the filter and closes the drawer. Edge-swipe opening and
closing stay enabled by default, and `ModalDrawerSheet(drawerState)`
handles system back.

**Alternatives considered:** keeping the dropdown (smaller change, but the
user asked for the familiar sliding session); a permanent drawer (always
uses horizontal space, wrong for a phone); a custom gesture detector
(unnecessary — Material 3 already provides edge swipe, scrim and back).

**Rationale:** No new dependency is needed; the drawer matches user
expectations and the unread counts are derived in memory from the article
list already observed by the ViewModel, so there is no schema or query
change. Counts follow refreshed and read-state changes automatically.

**Visual refinements (2026-11-22):** The sheet takes 80% of the screen
width, leaving a scrim strip whose tap dismisses the drawer. The
`fillMaxWidth` fraction intentionally overrides Material 3's default 360 dp
sheet cap so the same proportion holds on wider screens; a custom sheet
was unnecessary. The selected item has no filled container: only
its text turns primary, while badges keep the neutral colour. The list
begins one TopAppBar height (64 dp) down so its first row aligns with the
article list below the app bar.

**Consequences:** The drawer's content stays in the semantics tree while
closed but is not placed, so UI tests must scope assertions to visible
nodes. Focus returns to the hamburger after any drawer session closes —
including swipe-opened ones — following the Material 3 sample.
Swipe feel, scrim and TalkBack still need a device check; Robolectric
tests cover opening, selection, badges, close-on-select and many-feed
scrolling only.

## 2026-11-22 — Tags: model, storage, colour, and article filter

**Decision:** A tag is a global label with a name and one colour. Room schema
v6 adds `tags` (`id`, `name TEXT NOT NULL COLLATE NOCASE`, `color`, with a
unique name index) and `feed_tags` (feed/tag pair, both foreign keys cascading).
`TagRepository` owns the list, creates tags on demand (case-insensitive reuse),
and replaces a feed's whole selection in one transaction. A new tag's colour is
chosen randomly from a fixed palette of eight OLED-friendly colours, preferring
colours not yet in use; the palette excludes true black (invisible on the black
background) and the primary mint (reserved to mark a selected chip). Names are
trimmed and capped at 40 characters.

The feed form shows a tag picker above the name field in both the add name step
and the edit screen: a live-search input, an add button, and pill chips with a
colour dot, border, and primary fill when selected. The article list gains a
filter icon **next to** refresh (refresh is not replaced); it toggles an
accordion of the same chips below the top bar. Selecting tags narrows the list
with AND semantics. The first tag press cancels a feed filter, and picking a
feed in the drawer cancels the tag selection, so only one criterion is active.
Both the accordion state and the tag selection are session-only.

**Alternatives considered (storage):**

1. Room tables (chosen) — feeds share one tag registry, names are searchable,
   and the join table gives the article query a clean `@Relation`.
2. A serialized tag-name column on `feeds` — no migration beyond one column,
   but no global identity, no case-insensitive reuse, and fragile filtering.

**Alternatives considered (colour):**

1. Random palette choice, excluding black and primary (chosen, per the user) —
   no extra UI and dots remain visible and distinct; reuse is allowed once all
   eight colours are taken.
2. A palette picker beside the add button — explicit choice, but more UI and
   state for a first version where the user asked only for a name input.
3. Fixed colour per tag name hash — deterministic, but not the requested random
   assignment and prone to duplicate colours.

**Alternatives considered (filter data):**

1. Tags on `ArticleListItem` through a Room `@Relation` (chosen, per the user) —
   `ArticleFilter.ByTags` stays a pure predicate like `ByFeed`, and tag edits
   re-emit the observed list. A few test fixtures gained a defaulted field.
2. A separate feed-to-tags map in the ViewModel — smaller change to the list
   model, but filtering would depend on two synchronized flows.

**Alternatives considered (filter combination):** combining a feed filter with
tags using AND (rejected) — the user asked that the first tag cancel the feed
filter; clearing tags when a feed is picked makes the rule symmetric.

**Rationale:** Tags are local data created from the feed form and reused across
feeds, so the database is the authority. The palette and uniqueness rules keep
generated tags legible without adding a colour-management screen. The filter
reuses the `ArticleFilter` seam added for feed filtering, so storage,
repositories, and the derivation pipeline need no new query.

**Consequences:** Creating a tag writes it immediately, so abandoning the feed
form can leave an unused tag. A failed tag assignment on feed save is silent —
the feed is still saved and the selection can be edited later. Tag colours are
not user-editable yet; changing the palette changes only future tags. The
accordion and selection reset when the article-list ViewModel is recreated.
The Room `@Relation` query is annotated `@Transaction` so rows and their tags
come from one snapshot. Manual device verification of the picker, accordion,
and TalkBack is pending.

## 2026-11-22 — Unread chip in the tag filter

**Decision:** The tag accordion always starts with a fixed "Não vistos" chip.
"Unread" means the user has never opened the article (`lastReadAt == null`), not
that reading was completed. The chip's dot is plain white while inactive and
switches to `onPrimary` on the primary fill so it stays visible when selected.
The chip is always present, even when no tags exist, so the accordion is never
empty. Unread is the **only** criterion that may combine with a feed filter:
"Não vistos + TechFeed" shows unread articles from that feed, and "Não vistos +
Tech" shows unread articles from feeds tagged Tech. Ordinary tags remain
mutually exclusive with a feed — picking a feed clears tags, and picking a tag
clears the feed. "Todos os artigos" and "Mostrar todos" clear everything.

A later refinement replaced the sealed `ArticleFilter` variants with one
`ArticleFilter(feedId, tagIds, unreadOnly)` value object. All fields are
independent AND criteria; a `require` guard forbids feed+tags. Chip and drawer
selection are derived from this single filter, so the ViewModel no longer keeps
duplicate `selectedTagIds`, `unreadOnly` or `activeFilter` copies. Each user
action is a one-line filter transformation: feed selection keeps unread, tag
selection keeps unread but drops the feed, and toggling unread keeps everything
else. Deleting a filtered feed becomes `copy(feedId = null)`, preserving unread.

**Alternatives considered (filter model):**

1. Flags on the `ByFeed`/`ByTags` variants (tried, then rejected) — small diff,
   but duplicated the unread flag and predicate across two misleadingly named
   variants; the user asked for a non-hacky solution.
2. A single value object with optional fields (chosen) — one predicate, no
   variant casting in the UI, and exclusivity expressed as a ViewModel policy
   with a domain guard for the invalid combination.
3. A `Set<Criterion>` hierarchy — more extensible, but more machinery than the
   three criteria in the MVP need.

**Alternatives considered (appearance):**

1. White dot, primary fill when active (chosen, per the user) — consistent with
   selected tag chips; the dot darkens on the mint fill for contrast.
2. Always primary-filled — less consistent with the tag chips and ambiguous
   between active and inactive states.

**Rationale:** The user asked for the chip at the start of the tag filter, then
clarified that only it may combine with a per-feed filter. The observed list
already contains `lastReadAt`, so marking an article read re-emits the list and
removes it from the filtered result without a new query.

**Consequences:** The "Nenhuma tag ainda" placeholder and its string were
removed because the chip is always shown. Each supported combination has its
own banner label and empty state. The filter is session-only, like the feed and
tag filters. Adding a future criterion now means a field plus its picker, not a
new variant and a set of UI casts.

## 2026-11-22 — Tag management pages

**Decision:** The article-list three-dots menu gains a "Tags" item directly
under "Feeds". It opens a tags page with a live-search/add row shared with the
feed form's tag picker (`TagSearchField`), a row per tag with its colour dot,
and a trailing X that asks for confirmation before deleting the tag and its
feed assignments. Tapping a tag opens an edit page with the name field, an HSV
colour picker and an explicit "Salvar" button. Colour is edited with three
Material sliders (hue 0–360°, saturation and value 0–100%) plus a preview and
hex text; the pure conversions live beside `tagColorFromHex`. An "Anexar a
feeds" text button (primary text, trailing primary Add icon) opens a dialog on
the same page with a checkbox per feed; each toggle is written immediately and
writes are serialized so rapid toggles cannot land out of order. No Room
migration was needed: schema v6's `tags`/`feed_tags` tables already carry the
name and `#RRGGBB` colour, and only new DAO queries and repository methods
were added.

**Alternatives considered (colour picker):**

1. HSV sliders with a live preview (chosen) — any colour is reachable, no new
   dependency, and standard sliders are accessible to TalkBack.
2. Saturation/value square plus hue slider — nicer visual picker, but custom
   drag handling and extra accessibility work for little MVP value.
3. Third-party Compose colour-picker library — less code, but a new dependency
   that needs approval and may need R8 rules.

**Alternatives considered (feed attachment):**

1. Dialog on the edit page with instant toggles (chosen, per the user) — no new
   route, and the selection is visible next to the other tag fields.
2. Dedicated tag-to-feeds page — more room for many feeds, but an extra route
   for a short checkbox list.
3. Local selection applied on Save — fewer writes, but the user asked for
   toggles, and a separate save step would be easy to forget.

**Alternatives considered (delete):**

1. Confirmation dialog (chosen) — consistent with feed deletion; the message
   explains that feed links are removed but feeds and articles stay.
2. Delete on the X tap — faster, but an accidental tap silently unlinks the
   tag from every feed.

**Rationale:** Tags were already global Room rows with feed assignments, so
management screens are a UI and repository extension rather than a new model.
Sharing the search/add row keeps the feed form and tags page consistent. A dot
outline was added to `TagChip` so user-chosen black or mint stays visible on
the OLED background.

**Consequences:** New tags still get a random palette colour; only the edit
page can change it. HSV is the editor's source of truth so grey and black keep
their hue when a slider moves; the Colour is derived only for preview and
saving. The row's X button is a sibling of the clickable region so a delete
tap cannot also open the editor. The feed picker loads feeds once when the
page opens. Deleting a selected tag now clears it from the session-only
article filter. No new dependency or schema version; manual device
verification of the new pages is pending.

## 2026-11-22 — Tag edit: keep the assigned colour, no picker

**Decision:** The tag edit page no longer offers colour editing. The HSV
sliders, preview and hex text are removed; the page shows only the name field,
the "Anexar a feeds" row and "Salvar", with the attach row above Save. A tag
keeps the random palette colour it was created with. `TagRepository.update` is
rename-only and rewrites the stored colour instead of accepting one from the UI.
The now-unreachable `INVALID_COLOR` error, the HSV conversion helpers and their
tests, and the unused colour strings were deleted. This supersedes the colour
picker decision in the "Tag management pages" entry above.

**Alternatives considered:**

1. Keep the stored colour and hide only the sliders (chosen) — a rename never
   changes the tag's identity colour, and colour stays owned by the repository.
2. Generate a fresh random palette colour on every save — rejected: the colour
   would churn on every rename and could duplicate another tag's colour.
3. Keep a read-only colour preview on the edit page — rejected by the user, who
   wanted all colour UI removed; the dot remains visible on the tags list and
   chips.

**Rationale:** Colour assignment was already centralised in `TagRepository.create`
with the fixed OLED-friendly palette. Removing the editor makes the edit form
name-and-attachments-only and removes an entire UI path that let feed content
or a user pick invisible/duplicated colours. Putting the attach row before Save
matches the other forms, where the primary action stays last.

**Consequences:** To change a tag's colour the user must delete and recreate it.
No schema or migration change; no new dependency. The success path still returns
the stored `Tag` so callers see the unchanged colour. All 477 JVM tests pass and
the debug APK assembles; manual device verification is pending.

## 2026-11-23 — Article identity: guid first, link fallback, linkless entries stored

**Decision:** An entry is identified within its feed by its trimmed `guid`, or
by its trimmed `link` when the guid is absent. Entries with neither are skipped.
`articles.link` is now nullable (schema v7, hand-written `MIGRATION_6_7`, which
rebuilds the table and preserves all existing data and child rows). The two
unique indexes `(feedId, guid)` and `(feedId, link)` remain the storage
authority; chapters and metadata refresh use the same `guid ?: link` key. A
linkless article is readable, playable and summarizable, but "Abrir original"
and both share actions are hidden because there is no URL to open or share.

This supersedes the parts of the 2026-11-18 article-identity decision and the
2026-11-19 feed-item-mapping decision that said linkless entries are not stored
and that link is required.

**Alternatives considered:**

1. Keep `link` required and skip guid-only entries (the old behavior) —
   rejected: real feeds omit item links and then appear empty.
2. Add a derived `identityKey` column or a title slug — rejected by the user:
   the two existing unique indexes already express `feedId + guid` with link as
   fallback, and no extra derived data is needed.
3. Keep `link NOT NULL` with an empty-string sentinel — rejected: less honest
   than a nullable column and would need extra checks in every consumer.

**Rationale:** The fix stays small and readable: one shared identity helper, a
nullable column, and a table rebuild. No new column, no synthetic keys, no
change to the UI's existing "only open/share valid http(s) URLs" rule.

**Consequences:** Two entries with different guids but the same link still
merge into one row, because the link index remains a safety net. An article
that was first stored without a link keeps a null link forever; if a later
refresh supplies one, metadata is refreshed but the link column is not
overwritten. Entries with neither guid nor link are skipped so no invented
identity can create false duplicates. Verified with 490 passing JVM tests and a
successful debug APK assemble; manual verification of a linkless feed on a
device is still pending.

## 2026-11-23 — Feed-provided article image as a detail-screen hero

**Decision:** An article stores one nullable, validated `imageUrl` from the
feed's per-item image fields and shows it as a hero on the article detail
screen, directly after the title/metadata row and before the AI summary and
feed content. The URL comes from rssparser's `RssItem.image`, which already
merges `itunes:image` on the item, `media:thumbnail`, `media:content`, image
enclosures, `<image>`/`<thumb>` and the first image URL in the description or
content. It passes through `HttpUrlValidator`, the same gate used for links,
inline images and audio, and is validated again where the screen loads it. No
channel-level art is used as a fallback. Storage
is a nullable `articles.imageUrl` column (schema v8, hand-written
`MIGRATION_7_8`); `ArticleRepository.store()` refreshes it for existing rows
just like `audioUrl`, so a later refresh backfills older articles. When the
hero URL equals the first inline image block, that block is dropped so the
picture is not shown twice. Loading stays on demand through Coil — no local
image storage and no new dependency.

**Alternatives considered (source):**

1. Per-item fields via `RssItem.image` (chosen) — no raw XML code; the pinned
   parser already normalizes all the common tags. Trade-off: any
   `media:content` URL is treated as an image (a video URL just fails to
   decode), and the first image in a description may be a tracking pixel.
2. Also fall back to channel art (`itunes:image` on `<channel>`, RSS `<image>`,
   Atom `<icon>`) — gives podcasts show art on every episode, but that is not
   episode-specific and the user rejected it for this step.
3. A namespace-aware raw XML extractor preferring `itunes:image` and
   image-typed `media:content` — avoids the two trade-offs above, but
   duplicates parser work and adds a parsing/test surface with no current
   need.

**Alternatives considered (placement):**

1. Below the title and metadata row (chosen, per the user) — the image follows
   the article identity without pushing the title down.
2. Above the title — was the initial recommendation, but the user prefers the
   title first.
3. Also as a thumbnail in the article list — more UI and test surface; not
   requested.

**Rationale:** The requested feed formats are already understood by the
existing parser, so the smallest reliable change is to persist the resulting
URL and render it with the image stack already in place. The metadata-refresh
path avoids the trap where inserts use `OnConflictStrategy.IGNORE` and
existing rows would otherwise never gain the new field.

**Consequences:** Podcasts that only publish show art at the channel level
show no hero image; this is recorded in `LIMITATIONS.md` along with the two
parser trade-offs and the online-only image behavior. Existing articles get a
hero after the next successful refresh, not immediately after the app update.
A failed image decode leaves an empty space rather than a broken-article
error, matching the existing inline-image policy. All 503 JVM tests pass and
the schema export `8.json` is added; manual device verification of the
hero layout is pending.

## 2026-11-23 — OPML import/export and supporting refactors

**Decision:** The feeds page has a three-dot menu matching the article list's,
with "Importar OPML" and "Exportar OPML". Import reads a local document through
SAF, validates URLs locally, skips exact-URL duplicates and invalid entries,
flattens OPML folders, reports imported/duplicate/invalid counts, and never
fetches feeds. Export writes one flat `<outline>` per stored feed to a local
OPML 2.0 document. Three refactors were approved first: R1 extracted the shared
`TopBarOverflowMenu`; R2 replaced `FeedListUiState.deleteFailed` and its "shown"
callback with a `FeedListEvent` SharedFlow, as `TagListViewModel` already did;
R3 added `DocumentTextStore`, a small `ContentResolver` gateway with typed
results and a 2 MB read cap, wired in `AppContainer`.

**Alternatives considered (OPML parsing):**

1. A focused custom parser/writer using Android's `XmlPullParser` plus explicit
   attribute escaping (chosen) - no new dependency, full control over untrusted
   input (DOCTYPE rejection, size cap), and easy deterministic tests.
2. A third-party OPML library - wider format coverage but a new dependency and
   R8 review for a format subset Feedbil does not use.
3. Reusing `rssparser` - it parses RSS/Atom, not OPML; not applicable.

**Alternatives considered (file picking):**

1. SAF `OpenDocument`/`CreateDocument` with `rememberLauncherForActivityResult`
   in `FeedListRoute` (chosen) - no permissions, no `MainActivity`/NavHost
   changes, works at `minSdk 26`, and keeps file IO out of the ViewModel.
2. Launchers owned by `MainActivity` and passed through `AppContainer` - more
   plumbing for two actions.
3. An in-app file browser with storage permission - worse UX and an extra
   permission.

**Alternatives considered (import behavior):**

1. Local validation only, skip duplicates/invalid entries, partial success with
   counts (chosen) - works offline and is fast; imported feeds are refreshed by
   the existing refresh flow.
2. Fetching each imported feed before saving - slower and produces partial
   network failures for a bulk operation.
3. Mapping OPML folders to Feedbil tags - rejected as scope expansion; folders
   are flattened.

**Alternatives considered (document IO placement):**

1. A small gateway with typed results and capped reads (chosen) - the Composable
   only launches the picker and passes plain text to the ViewModel; IO and
   failure paths are testable with Robolectric.
2. Opening streams directly in `FeedListRoute` - less code, but platform IO and
   error mapping leak into UI code.
3. Giving the ViewModel a `Uri` - couples every ViewModel test to Android.

**Rationale:** The article list already had exactly the dropdown behavior the
user asked for, so extracting it avoided duplicating menu and measurement code.
The feed list's boolean-backed delete failure was the last state-based snackbar;
converting it before adding three more messages keeps repeated failures visible
and removes "shown" callbacks. SAF needs a Context and a Uri but the ViewModel
should stay platform-free, hence the document gateway.

**Consequences:** No schema or dependency change. The 2 MB cap and DOCTYPE
rejection make imported documents safe to parse; an unclosed root is rejected
explicitly because Android's pull parser tolerates it. Real SAF pickers and
TalkBack still need a device check. All 536 JVM tests pass and the debug APK
assembles at the end of the feature. A follow-up review refined D4 by dropping
the planned `application/xml` MIME fallback: SAF cannot distinguish a rejected
type from a cancelled picker, so retrying would re-prompt after every
cancellation; export uses `text/x-opml` with a `.opml` suggested name. The same
review tightened blank-title fallback, applied the feed-form name rule to
imported names, and fixed two tests that did not exercise their stated behavior.

## 2026-11-24 — OPML import preview

**Decision:** Reading an OPML file no longer imports immediately. It opens a
review dialog on the Feeds page listing every outline with its name and URL.
New, valid rows start checked and can be excluded; rows whose URL is already
stored or repeated in the file, and rows with an invalid URL or unusable name,
are disabled with a reason. Confirming stores only the kept rows and reports
imported + skipped counts; cancelling stores nothing. A malformed document still
fails with no changes. Only the checkbox row was extracted into a shared
`ui/common/CheckableRow`, used by both this dialog and the tag page's feed
picker.

**Alternatives considered (presentation):**

1. A dialog on the Feeds page, matching the tag page's "Anexar a feeds" picker
   (chosen) - no new route or ViewModel, and the selection stays with the
   feed-list state that already owns import.
2. A dedicated preview screen - more room for long documents, but a new route,
   screen and state hand-off for the same short interaction.
3. A generic "selection dialog" component for both features - rejected: the tag
   picker saves on each toggle with no confirm button, while import needs
   disabled rows and confirm/cancel, so the shared parameter list would grow to
   cover two different flows.

**Alternatives considered (invalid and duplicate rows):**

1. Show them disabled with a reason (chosen) - the user sees why a subscription
   from the file is missing; "Endereço inválido" and "Nome inválido" stay
   accurate instead of a single generic message.
2. Hide them - a shorter list, but entries disappear without explanation.
3. Let the user enable a duplicate row - rejected because it would violate the
   app's one-feed-per-URL rule; the storage index would reject it anyway.

**Alternatives considered (result message):**

1. Imported + skipped counts (chosen) - one number for what changed and one for
   everything left out (duplicates, invalid and deselected rows).
2. Keep the old imported/duplicate/invalid triple and add deselected - four
   counts make a simple snackbar harder to read.

**Rationale:** Import is a bulk write with no undo, so showing what will be
written first matches the user's existing tag-assignment pattern. The first
occurrence of a repeated URL stays importable, matching the previous behavior;
later occurrences are disabled. Name resolution moved into one helper used by
preview and insert, so the displayed name is exactly the one stored. The
ViewModel owns selection so it survives rotation, and the document remains
plain text - SAF/IO still live in the Route.

A review pass also fixed three gaps: a valid document with no outlines now
reports "Nenhum feed encontrado no arquivo." instead of doing nothing visibly;
a synchronous guard prevents a second confirm tap from writing the selection
twice and producing a false failure; and disabled rows' checkboxes carry a
content description combining the feed name with the reason so TalkBack can
associate them. The preview uses a `LazyColumn` because the 2 MB document cap
allows thousands of outlines.

**Consequences:** `OpmlService.import` was split into `prepare` and
`importSelected`; callers and tests were updated. No schema, dependency,
picker or navigation change. TalkBack on the disabled rows and dialog layout
still need a manual device check. All 546 JVM tests pass and the debug APK
assembles.

## 2026-11-24 — Background downloads (podcast episodes and AI model)

**Decision:** Downloads run in a WorkManager one-time worker that promotes
itself to a data-sync foreground service, using one OkHttp streaming
downloader with `.part` files, HTTP Range resume and a URL sidecar so a stale
partial from another source is never appended. A `downloads` Room table
(schema v9) is the single source of truth for transfer state; episode rows
cascade with their article and their files are removed by retention cleanup.
Both the model and episodes use this subsystem. Downloads continue when the
app is backgrounded, the screen closes or the process dies, and a completion
notification is posted on a separate id from the foreground progress
notification.

`POST_NOTIFICATIONS` is requested contextually on the first download after a
one-time rationale popup explaining that notifications show progress and the
finished state. If permission is denied, the download still runs and a short
note explains that notifications are unavailable. The AI model popup gains
"Continue lendo": dismissing it (by button, back or outside tap) keeps the
transfer running; "Cancelar download" cancels the work and removes the file.
Episode downloads are started from the mini-player; a completed download is
played from its local file, falling back to the feed URL when absent.
Tapping the episode notification opens that article via an activity extra.

**Alternatives considered:**

1. WorkManager + data-sync FGS (chosen) — survives process death, one shared
   engine for media and the model, and the same dependency the daily
   recommendation plan will need. Cost: a new pinned dependency, two new
   permissions and notification permission handling.
2. Media3 `DownloadService` — media-specific and brings its own cache/database;
   it cannot serve the model file without a second subsystem.
3. System `DownloadManager` — least code, but limited progress/branding and
   the model would need relocating and size validation outside `filesDir`.

**Supersedes:** the 2026-11-21 podcast decision's "no download, no on-device
cache, no offline audio" point and the M6 "foreground-only model download"
choice (also listed as deferred in `LIMITATIONS.md`). The model file name and
expected byte count are unchanged; `ModelManager` now only owns file identity
and state mapping, while the transfer lives in the download subsystem.

**Rationale:** The user asked for user-selected episode downloads and the same
background behavior for the ~2.59 GB model. A single resumable engine avoids
duplicating cancellation, notifications and progress UI. The rationale popup
and "Continue lendo" follow the user's explicit request to keep downloading
after leaving the popup rather than treating dismissal as cancellation.

**Consequences:** Room schema v9 takes the version slot the daily
recommendation plan had reserved; that plan's tables shift to v10/v11 when
implemented. WorkManager's library manifest also brings `ACCESS_NETWORK_STATE`,
`WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED`; the app still does not read
connectivity state in its own code. Data-sync foreground services have a time
cap on recent Android versions and Doze can delay work; a very slow model
transfer can be interrupted and resumes on the next launch. There is no
download size quota in this pass. Verified 2026-11-24: all 575 JVM tests pass
(0 failures) and both debug and release APKs assemble. Manual device checks of
background execution, notifications, offline playback and TalkBack remain.
