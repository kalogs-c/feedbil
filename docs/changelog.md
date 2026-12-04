# Post-MVP changelog

Completed post-MVP work, in the order it happened. This file is history:
read it only when a task needs the record of a specific change. Binding
decisions live in `DECISIONS.md` and `docs/decisions/`; open work lives in
`docs/plans/` and `STATE.md`.

## Completed work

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

### Post-MVP — hide the chapters bar when an episode has no chapters (2026-11-25)

The podcast mini-player no longer shows the current-chapter row or the
"Capítulos" button when the feed supplies no chapters; the scrubber and
play/pause controls stay in place. The chapter sheet is gated by the same
condition, so its empty-state message and the `player_no_chapters` string were
removed. "Sem capítulo" still appears when chapters exist but playback is before
the first one. Compose tests cover both the empty and pre-first-chapter cases.
All 592 JVM tests pass (0 failures) and the debug APK assembles. Manual device
verification of the shorter player bar is pending. No `DECISIONS.md` entry:
presentation-only change using existing patterns.

### Post-MVP — chapter sheet rows fit wrapped titles (2026-11-25)

A chapter row in the "Capítulos" sheet no longer clips a title that needs more
than one line: its fixed 56 dp height became a minimum, so the row grows while
one-line rows and the tap target stay the same. A Compose regression test
asserts a multi-line row exceeds 56 dp and fails against the old fixed height.
All 593 JVM tests pass (0 failures); debug and release APKs assemble. Device
verification of long titles and font scaling is pending. No `DECISIONS.md`
entry: presentation-only fix.

### Post-MVP — tags in OPML import and export (2026-11-25)

OPML export now adds each feed's tags as a standard OPML 2.0 `category`
attribute. Names with `,`, `/` or `%` are percent-escaped so they round-trip;
import decodes them, validates with the tag-name rule, reuses local tags by name
and attaches them only to newly stored feeds. The preview lists tags per row and
the result snackbar counts skipped tag values. Duplicate feeds stay untouched,
colours and unassigned tags are not exported, and other readers' slash
categories are kept as literal flat names. No schema, dependency or picker
change. A review pass escaped XML attribute whitespace, added an export → import
round-trip test for special tag names, aligned the skipped-tag count with the
skipped-feed count and moved the tag separator into a string resource. All 602
JVM tests pass (0 failures) and both debug and release APKs assemble; device
checks of the dialog and TalkBack remain pending. Decision and alternatives are
in `DECISIONS.md`; limits in `LIMITATIONS.md`.

### Post-MVP — behavior-preserving cleanup (2026-11-26)

A review pass removed duplication without changing behavior: the URL uniqueness
check in `FeedFormViewModel`, the repeated filtered-empty `when` in
`ArticleListScreen` and the tag picker block in `FeedFormScreen` now each have a
single implementation. The last `!!` in `BackgroundFileDownloader`, the
generated example tests and a forward reference in `AppContainer` were also
removed. A code-review and a simplify pass found no functional issue; the
latter dropped an over-engineered result type in favour of the simpler helper.
All 601 JVM tests pass (down one because the generated example test was
deleted). No decision, schema, UI text or dependency change.

### Post-MVP — one HTML entity decoder (2026-11-26)

`ArticleContentFormatter` and `ChapterExtractor` now share `domain/HtmlEntities`:
one named-entity table, one numeric-reference decoder and one code-point guard.
This is an intentional behavior fix, not just deduplication. Chapter titles
now decode named entities such as `&hellip;`, `&eacute;` and `&copy;` that
article bodies already decoded, uppercase spellings (`&AMP;`, `&HELLIP;`) decode
in both places, and `&nbsp;` in a chapter title stays a non-breaking space.
Chapter titles also inherit the article-side 12-character limit on references.
Unknown or malformed references stay literal and URLs are still sanitized after
decoding. All 612 JVM tests pass (0 failures); no schema, dependency or UI
string change, and no decision needed for the pure domain helper.

### Post-MVP — settings page shell (2026-11-26)

The article list's three-dots menu now has a "Configurações" entry that opens a
new `ui/settings/SettingsScreen`: a top bar with a back button and four
placeholder rows — IA model from a Hugging Face file, per-feed article
retention, background sync interval and appearance. Each row shows "Em breve";
no setting has behavior yet, and no ViewModel, storage, dependency or existing
screen behavior changed. New pt-BR strings, a gear icon and an a11y test for
the new menu item were added. All 613 JVM tests pass and the debug APK
assembles. Manual device verification of the menu, the page and TalkBack is
pending. No decision entry: this is a presentational page using the
already-approved string-route and menu patterns.

### Post-MVP — configurable retention defaults (2026-11-26)

The settings page's retention placeholder became two interactive rows: article
age (Desativado/7/14/30/60/90 days) and articles per feed
(Desativado/25/50/100/200/500). Saving a preset stores global defaults in
SharedPreferences and shows an auto-dismissing note that they apply on the next
refresh or startup; the other three rows stay "Em breve". Defaults remain 7
days and 100 articles. `ArticleRepository` resolves limits through one seam for
future per-feed overrides. Decision recorded in `docs/decisions/`; 637 JVM
tests pass and the debug APK assembles. Device verification is pending.

### Post-MVP — dedicated retention page (2026-11-28)

The settings page's two retention rows moved to a new `ui/settings/RetentionScreen`.
Settings now shows one "Retenção de artigos" entry with the current limits
(e.g. "7 dias · 100 artigos"); tapping it opens the page with the two unchanged
rows and preset dialogs. `SettingsViewModel` became `RetentionSettingsViewModel`
and is shared by both destinations so the summary updates after a change. Added
pt-BR summary and navigation strings, split/renamed the Compose tests, and
covered the navigate-change-back flow. 644 JVM tests pass and the debug APK
assembles. Device verification is pending. No decision: a presentational reuse
of the approved string-route navigation pattern.

### Post-MVP — removed the appearance placeholder (2026-11-28)

The settings page no longer shows the "Aparência" row: only the IA model and
background sync remain as "Em breve" placeholders alongside the retention entry.
The unused `settings_theme` string and the a11y test's placeholder-row count
were updated. No behavior, navigation, storage or dependency changed; no
decision needed. The JVM suite still has 644 tests and the debug APK assembles.
Device verification of the settings page is pending.

### Post-MVP — AI model configuration (2026-11-28)

Settings' "Modelo de IA" row now opens a dedicated page. Gemma 4 E2B stays the
only downloadable model and reuses the existing WorkManager transfer and
notification rationale; other models are streamed in from a locally picked
`.litertlm` file via SAF. The active model is persisted in SharedPreferences,
`ModelManager` exposes Gemma's status separately from the active model, and
`LiteRtArticleSummarizer` recreates its native engine when the path changes.
Switching clears cached article summaries with a DAO update (no migration).
Decision recorded in `docs/decisions/`; 674 JVM tests pass and the debug APK
assembles. The rebuilt debug APK was installed and launched on the user's
device. Device verification of the page and file picker is pending.

### Post-MVP - Periodic background feed sync (2026-11-28)

The settings page's "Sincronização em segundo plano" placeholder is now a real
two-step page: a top-bar switch (off by default), a preset interval (15 min to
7 days) and an opt-in "notificar novos artigos" option. A WorkManager periodic
worker reuses `FeedRefreshService`; `ArticleRepository.storeTracking` reports
which new articles survived retention, and a dedicated notifier builds the
pt-BR title/body with up to three feed-level tags. Notification permission has
its own rationale flag and channel, separate from downloads. The enabling
decision supersedes the M4 "no background work" rule for feed sync; 705 JVM
tests pass and the debug sources compile. Device verification is pending.

### Post-MVP — no launch refresh with background sync (2026-11-28)

`ArticleListViewModel` now reads the background-sync setting at its one-time
launch trigger and skips the automatic refresh when the schedule is enabled;
when it is off, behavior is unchanged. Manual refresh and the periodic worker
still call `FeedRefreshService.refreshAll()` directly. A decision file records
the change and supersedes the unconditional launch rule; `LIMITATIONS.md` notes
that a cold launch can show articles up to one interval stale. 706 JVM tests pass
and the debug APK assembles. Device verification is pending.

### Post-MVP - Sync notification wording (2026-11-28)

The notification body now puts the tag names first: "Em x", "Em x e y",
"Em x, y e z", and "Em x, y, z e mais" for more than three tags (no count).
The old "Na tag"/"Nas tags" strings and the plural tail were removed; the join
rule is a pure helper with JVM tests. Presentation-only change; the suite has
712 JVM tests, all passing, and the debug sources compile.

### Post-MVP - Pull-to-refresh on the article list (2026-11-28)

The top-bar refresh icon was removed; pulling down on the article list now
triggers the same `ArticleListViewModel.refresh` path via Material3's
`PullToRefreshBox`. An "Atualizar" overflow-menu entry keeps an accessible tap
path, and the empty, loading and error states keep their existing retry
buttons. The menu item is disabled while a refresh is in progress, matching the
old icon. The new decision supersedes the old top-bar/no-pull-to-refresh rule.
The suite has 715 JVM tests, all passing, and the debug APK assembles; the
Robolectric gesture test covers the threshold but real-device swipe feel and
TalkBack behavior remain for the user to verify.

### Post-MVP — Battery warning for background sync (2026-11-29)

Enabling background sync now shows a "Bateria e sincronização" dialog explaining
that OEM battery restrictions can silently stop the periodic job. "Entendi"
dismisses it; "Abrir bateria" opens the system battery-optimisation allowlist,
with a fallback to the app's details page. The warning appears on every
activation; no permission or schedule behavior changed. A device test confirmed
that One UI's "Unrestricted" setting was the missing piece. Review feedback
added intent/fallback tests and kept the dialog open when no settings screen
can be launched. The suite has 723 JVM tests, all passing, and the debug APK
assembles. Decision and alternatives: `DECISIONS.md`; dialog and deep-link
device checks remain pending.

### Post-MVP - Feed name in the article top bar (2026-11-29)

The article detail top bar now shows the current name of the feed instead of
the generic "Artigo". The name is read from storage when the article opens, so
renames are reflected; a missing or failing lookup falls back to the generic
title. Presentation-only change. The suite has 727 JVM tests, all passing, and
the debug APK assembles. Device verification is pending.

### Post-MVP - Feedbil title in the article list (2026-11-29)

The article list top bar now shows "Feedbil" instead of "Artigos". It reuses
the existing `app_name` string; the unused `articles_title` resource was
removed. Presentation-only change: no navigation, refresh, or filter behavior
changed. The suite has 727 JVM tests, all passing, and the debug APK assembles.
The app was installed and launched on SM-S928B; visual and TalkBack verification
is pending with the user.

### Post-MVP - Daily-recommendation runtime spike (2026-11-29)

Step 1 of the active plan upgraded LiteRT-LM to 0.20.0 and Kotlin to 2.4.21
(KSP and AGP unchanged); all other library pins stayed put. A temporary
debug-only activity verified EmbeddingEngine with EmbeddingGemma 2 Text 270M on
SM-S928B and was then removed. No feature code shipped. The suite has 727 JVM
tests, all passing, and both debug and release APKs assemble. Decisions D1,
D2, D5 and D9 are in `DECISIONS.md`; summary generation with the new runtime
still needs a device check.

### Post-MVP — Daily-recommendation history storage (2026-11-29)

Step 2 of the active plan adds a `recommendations` Room table keyed by article
id with cascade delete, delivery/open timestamps, explanation, score and skip
reason, plus a small repository. It ships in schema v10 (`MIGRATION_9_10`,
because v9 was taken by downloads) with an exported schema and migration tests.
The suite has 733 JVM tests, all passing, and both APKs assemble. Decision D4
and alternatives: `DECISIONS.md`.

### Post-MVP — Daily-recommendation interest profile (2026-11-29)

Step 3 of the active plan adds a pure `domain/recommendation` layer: typed
interaction signals, a 7-day window with 3-day-half-life decay, unit-normalized
interest vectors and feed weights. Missing, zero or malformed vectors are
skipped and cold start returns `InsufficientHistory`. No Android, Room or AI
dependencies. The suite has 743 JVM tests, all passing, and both APKs assemble.
Decision D8 and alternatives: `DECISIONS.md`.

### Post-MVP — Daily-recommendation embedding wrapper (2026-11-29)

Step 4 of the active plan generalizes `ModelManager` into spec-driven download
slots, giving the embedding model its own file and transfer id while summary
behavior stays unchanged. `ArticleEmbedder` wraps LiteRT-LM with typed failures
and closes its engine after each batch. The suite has 754 JVM tests, all
passing, and both APKs assemble. A temporary device check on SM-S928B embedded
real text in 819 ms with a 768-dim result; the throwaway activity was removed.
Decisions D1/D2 are in `DECISIONS.md`.

### Post-MVP — Daily-recommendation embedding cache (2026-11-29)

Step 5 of the active plan adds a v11 `article_embeddings` table with cascade
delete, model id, dimension and a validated FloatArray BLOB, plus a repository,
sanitizing text builder and bounded cache service. At most 10 prefixed vectors
are stored per run; model or dimension changes make rows stale. The suite has
772 JVM tests, all passing, and both APKs assemble. Decision D7 and
alternatives: `DECISIONS.md`.

### Post-MVP — Daily-recommendation ranker (2026-11-29)

Step 6 of the active plan adds a pure `RecommendationRanker`: it excludes read,
recommended and short-text articles, scores semantic similarity, recency, feed
novelty and quality, and returns a selected article with a score breakdown or a
typed skip reason. The recalibrated 0.70 threshold and deterministic
tie-breaking are covered by hand-built-vector tests. The suite has 782 JVM
tests, all passing, and both APKs assemble.

### Post-MVP — Daily-recommendation explanation text (2026-11-29)

Step 7 of the active plan adds a bounded pt-BR prompt, a typed explanation
mapper and a pure notification-content builder. Empty, overlong or failed model
output yields no notification (D6/D10); every ready sentence is framed as a
suggestion. The `Bom dia Feedbil` title is a string resource and the existing
summarizer is reused. The suite has 794 JVM tests, all passing, and both APKs
assemble.

### Post-MVP — Daily-recommendation orchestrator (2026-11-29)

Step 8 adds a UI-independent `DailyRecommendationService` that refreshes feeds
within a bounded budget, fills embeddings, profiles existing signals, ranks,
checks model availability, generates an explanation and persists a pending
selection before returning a typed result. Same-day retries close at 11:00 and
pending selections survive process death (D11); stored podcast progress uses
the latest position past one minute (D12). No notification is posted. The suite
has 819 JVM tests, all passing, and both APKs assemble.

### Post-MVP — Daily-recommendation delivery (2026-11-29)

Step 9 adds the D3 Settings-page opt-in (on/off, one-time rationale, permission
and embedding download), a dedicated notification channel with an immutable
per-article deep link, and delivery that re-checks the article before posting.
Taps open the exact article and record its opened time. The summary model is
never auto-downloaded; the embedding file-import fallback stays deferred.

### Post-MVP — Daily-recommendation scheduling (2026-11-29)

Step 10 replaces the app-start trigger with an isolated WorkManager one-time
chain. A pure `NextRunCalculator` targets the next local 08:30 (DST-safe).
App start uses `KEEP` unless the stored zone or DST offset changed; re-enabling
uses `REPLACE`, and the worker appends exactly one successor on every path.
Only `Ready` is posted; retryable days get a same-day retry before the 11:00
cut-off (D11), disabling cancels the chain, and a revoked permission skips
inference. The suite has 875 JVM tests, all passing, and both APKs assemble.

### Post-MVP — Daily-recommendation hardening (2026-11-30)

Step 11 closes the active plan. Startup now deletes undelivered selections from
earlier local days (D13), so their articles can be recommended later; delivered
history and embedding cascades are untouched. Delivery now marks the row before
posting and clears the mark on a refused post, so a crash cannot leave a posted
row looking stale. Skip reasons remain typed results and worker log lines, and a
mid-process timezone change is applied at the next launch. New storage and
service tests cover stale cleanup, delivery ordering, combined retention cascades
and delivered-row idempotence. The suite has 879 JVM tests, all passing; the
device checklist is user-run.

### Post-MVP — Date-only retention count trim (2026-11-30)

Count retention no longer prefers unread articles: `ArticleDao.trimToLimit` now
keeps the newest `maxArticlesPerFeed` rows by `publishedAt DESC, id DESC`. This
removes the refresh cycle where read rows were trimmed, reinserted from the feed
as unread, and lost attached state. Storage/repository tests were updated and a
same-timestamp id tie-breaker test added. The resurrection case (deleted row
still served by feed, reinserted as fresh) remains a known follow-up; see
`docs/decisions/2026-11-30-retention-count-trim-date-only.md` and
`LIMITATIONS.md`. Targeted and `com.kalogsc.feedbil.data.*` unit tests passed;
debug APK installed and launched on SM-S928B. Not committed.

### Post-MVP - Refresh dispatcher hygiene (2026-11-30)

`FeedRefreshService.refreshAll()` now runs its whole body on the injected IO
dispatcher, so manual and launch refreshes no longer perform retention's file
cleanup on Main. Cancellation during cleanup is rethrown instead of being
logged as a cleanup failure. A focused test checks that cleanup uses the
injected dispatcher. `com.kalogsc.feedbil.data.*` unit tests (292) pass; the
debug APK was installed and launched on SM-S928B. Not committed.

### Post-MVP — Rapid back and drawer-tap hardening (2026-11-30)

User back and save-completion pops now use the destination-scoped
`dropUnlessResumed` guard and pop only when another destination remains, so a
stale second tap cannot empty the NavHost. The hamburger stays responsive during
navigation transitions; a one-flight job and settled-state checks still prevent
competing drawer animations. Navigation uses spring fades instead of the default
700 ms tween. Tests cover root back safety, unsettled drawer states and a
hamburger tap at `STARTED`. The full JVM suite (893 tests) passes; the debug APK
installed and cold-launched on SM-S928B. Not committed.

### Post-MVP — Embedding input length cap (2026-11-30)

The daily cache failed on device with `INFERENCE_FAILED`: 384-character article
text tokenized to 134 tokens, above the model's 128-token signature. The
embedding text cap is now 320 characters including the task prefix; a temporary
device probe confirmed 10 vectors are stored. A regression test covers
truncation, and `LIMITATIONS.md` records the excerpt-only indexing. The full JVM
suite (894 tests) passes; debug and release APKs assemble and the debug APK
installed and launched on SM-S928B. Not committed.

### Post-MVP - Daily notification branding and expandable text (2026-11-30)

The daily recommendation notification now uses a dedicated monochrome `fb`
logo icon instead of the download arrow, and its generated explanation is shown
with BigTextStyle so the full text is available when expanded. Robolectric
asserts the icon and big-text extra; the suite passes and the notification was
re-posted on SM-S928B for a visual check. Not committed.

### Post-MVP - Daily-recommendation review fixes (2026-11-30)

Notification posting now uses a shared helper: before Android 13 it reads the
app-level notification switch instead of the nonexistent runtime permission, so
the opt-in works on API 26-32. Delivery also skips when the dedicated channel is
disabled, avoiding wasted inference. The 08:30 chain persists its absolute
target and no longer replaces a due or running request after a DST or zone
change; only a future request is re-targeted, and only on a zone-id change. The
prompt and body word budgets share one constant, a lowercase "Pode interessar"
prefix is normalized, and a behavior-neutral pass split the worker and collapsed
repeated service branches. New tests cover the permission helper, blocked
channel, schedule target and prefix normalization. The full JVM suite (905 tests)
passes; both APKs assemble; the debug APK cold-launched on SM-S928B. Not
committed.

### Post-MVP - Article search (2026-11-30)

The article list top bar now opens an inline search field. A local, accent- and
case-insensitive pass over titles and feed excerpts runs on every keystroke; a
debounced EmbeddingGemma pass then reranks those matches and adds up to six
related articles from cached vectors. Search stays text-only when the model or
vectors are missing, offers the existing 165 MB embedding download once, and
backfills vectors in bounded sessions at launch, after refresh and after the
download. Hybrid merging, coordinator budgets, the semantic searcher and the
ViewModel states have JVM tests; the full suite (950 tests) passes. Device
quality, latency, TalkBack and the provisional semantic floor are user checks.
Decision: `DECISIONS.md`. Not committed.

### Post-MVP - Vantage reader pass (2026-11-30)

The article list now uses 16 dp gutters, 4 dp blue-black date panels, quiet
400-weight labels, hairline rows, full reading line height, medium unread titles
and an em-dash metadata separator. Filter pills keep a 32 dp visual with a
48 dp touch target. Search is an outlined blue-black field with lime focus.
Article detail frames the inset hero with four 10 dp steel ticks, uses 4 dp
images, a flat summary panel, lighter feed headings, left-rule quotes and
row-ruled tables. The suite (953 tests) passes and both APKs assemble; the
debug APK was installed and launched on SM-S928B. Device checks remain with
the user.

### Post-MVP - Vantage reader refinements (2026-11-30)

The search field returned to its previous fully transparent treatment. Tag
filter chips returned to their previous 32 dp layout and 8 dp gaps, and the
primary accent returned to the original mint (`#9CD3B3` / `#073822`). The
Vantage blue-black surfaces, steel rules, typography and hero frame remain.
The full suite (953 tests) passes and both APKs assemble; the debug APK was
installed and launched on SM-S928B. Not committed.

### Post-MVP - Remove hero corner frame (2026-11-30)

The article hero image no longer carries Vantage corner ticks. It stays a
full-width image with the shared 4 dp corner shape; no other reader geometry
changed. The full suite and both APKs are verified, and the debug APK is
installed on SM-S928B.

### Post-MVP - Relative article image URLs (2026-11-30)

Inline article images with root-, path- or protocol-relative `src` values now
resolve against the article's validated link and pass HTTP(S) validation again
before Coil loads them. Absolute image URLs keep their existing behavior, and
images without a usable article link remain omitted. Ten regression tests
cover resolution and rejection paths. The full JVM suite (963 tests) passes and
the debug APK assembles and was installed and launched on SM-S928B; user
verification of the reported feed is pending.




### Post-MVP - Tag-triggered releases (2026-11-30)

The Release workflow now runs only for `vMAJOR.MINOR.PATCH` tags instead of
every push to `main`. `versionName` comes from the tag and `versionCode`
from `major*10000 + minor*100 + patch`; each tag publishes its own release
with `feedbil-<version>.apk`, and `make_latest` keeps the
`/releases/latest` link working. Malformed tags fail before the build. The
version script was checked locally in bash; the first tag push, and the
one-time removal of the old `latest` release, are still to be done.

### Post-MVP - Playback notification opens the playing episode (2026-12-03)

The media notification's tap target now carries the article id of the episode
in the shared player, so tapping it opens that episode's detail instead of the
article list. The service retargets the same PendingIntent token whenever the
player's media item changes; playback is not restarted because the detail
screen adopts the live player snapshot. A null or non-numeric media id keeps
the previous main-page behavior. Four intent tests cover the mapping, token
stability, launch flags and the feed-sync token boundary, and the full JVM
suite (967 tests) passes. The debug APK was installed and launched on
SM-S928B; user verification of the notification tap is pending.

### Post-MVP - Multiple daily recommendation schedules (2026-12-04)

Daily recommendations now accept up to ten user-chosen times, each repeating
every day and delivering its own on-device suggestion. Every occurrence is an
independent WorkManager request, so a late or retrying slot never blocks
another; retries align to the 30-minute grid and stop at 2h30 or 30 minutes
before the next slot. The notification greeting follows the real delivery hour
("Bom dia", "Boa tarde", "Boa noite"). Slot progress is derived from the
existing recommendation rows inside `[slot, nextSlot)`; the day-state store
and the fixed 08:30/11:00 contract were removed without a schema change. The
Settings page gained an "Adicionar horário" row, a schedule list with a
last-schedule guard and a 24-hour dial dialog. The full JVM suite (1016 tests)
passes. Device review of the list, dialog, TalkBack and multi-slot delivery is
pending. Decision: D14.