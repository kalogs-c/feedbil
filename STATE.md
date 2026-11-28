# Current state

**Updated:** 2026-11-28

## Where the project is

The eight MVP milestones are complete (2026-11-19). Everything after that is
post-MVP work, recorded in `docs/changelog.md`; decisions that still bind the
code are indexed in `DECISIONS.md`.

Last completed work: AI model configuration (2026-11-28). The settings page's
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

Daily personalized article recommendation:
`docs/plans/daily-recommendation.md`. Step 1 (embedding runtime and model
spike) has not started and is blocked on decisions D1 and D2. Get those
approved before writing feature code.

## Open questions

- D1 (embedding runtime) and D2 (embedding model and delivery) are unresolved.
- D3–D10 have recommendations in the plan but are not approved yet.

## Pending device verification (user)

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

## Not needed for most tasks

`docs/changelog.md` (history) and `LIMITATIONS.md` (grep it by topic instead
of reading it whole).
