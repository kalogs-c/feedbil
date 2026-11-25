# 2026-11-24 — OPML import preview

**Status:** Active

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
