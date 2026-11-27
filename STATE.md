# Current state

**Updated:** 2026-11-26

## Where the project is

The eight MVP milestones are complete (2026-11-19). Everything after that is
post-MVP work, recorded in `docs/changelog.md`; decisions that still bind the
code are indexed in `DECISIONS.md`.

Last completed work: the settings page's retention rows are now functional
(2026-11-26). Two preset dialogs set a global article age limit and per-feed
article cap, with "Desativado" meaning no limit; defaults stay 7 days and 100
articles. Values are kept in SharedPreferences and read at prune time, so a
change applies on the next refresh or startup, with a snackbar note. The IA
model, background sync and appearance rows remain "Em breve" placeholders.
Earlier the same day, article content and podcast chapter titles started
sharing `domain/HtmlEntities`, so both decode the same named and numeric
entities. The suite has 636 JVM tests, all passing, and the debug APK assembles.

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
- Settings page: three-dots menu entry, back and TalkBack.
- Retention rows: current values, preset dialogs, selection and the save
  snackbar, including TalkBack and font scaling.

## Not needed for most tasks

`docs/changelog.md` (history) and `LIMITATIONS.md` (grep it by topic instead
of reading it whole).
