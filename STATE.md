# Current state

**Updated:** 2026-11-28

## Where the project is

The eight MVP milestones are complete (2026-11-19). Everything after that is
post-MVP work, recorded in `docs/changelog.md`; decisions that still bind the
code are indexed in `DECISIONS.md`.

Last completed work: the "Aparência" placeholder was removed from the settings
page (2026-11-28). The page now has the "Retenção de artigos" entry plus two
"Em breve" rows (IA model and background sync); the unused `settings_theme`
string and the a11y row-count assertion were updated. Earlier the same day,
article retention moved to its own page: settings shows one "Retenção de
artigos" entry with the current limits (e.g. "7 dias · 100 artigos"); tapping it
opens `ui/settings/RetentionScreen`, which holds the two unchanged rows and
preset dialogs. `SettingsViewModel` became `RetentionSettingsViewModel` and is
shared by both destinations, so returning to settings shows freshly saved
values. The suite has 644 JVM tests, all passing, and the debug APK assembles.
Previously (2026-11-26), those preset dialogs made retention configurable with
"Desativado" meaning no limit; values are kept in SharedPreferences and read at
prune time, so a change applies on the next refresh or startup, with a snackbar
note. Article content and podcast chapter titles share `domain/HtmlEntities` for
decoding.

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
- Settings page: three-dots menu entry, back, retention entry navigation with
  its current-values summary, and TalkBack.
- Retention page: back, two rows, preset dialogs, selection and the save
  snackbar, including TalkBack and font scaling.

## Not needed for most tasks

`docs/changelog.md` (history) and `LIMITATIONS.md` (grep it by topic instead
of reading it whole).
