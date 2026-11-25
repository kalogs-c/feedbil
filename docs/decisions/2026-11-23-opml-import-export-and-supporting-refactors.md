# 2026-11-23 — OPML import/export and supporting refactors

**Status:** Partly superseded by [OPML import preview](2026-11-24-opml-import-preview.md): import now opens a preview instead of importing immediately.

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
