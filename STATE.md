# Current state

**Updated:** 2026-11-26

## Where the project is

The eight MVP milestones are complete (2026-11-19). Everything after that is
post-MVP work, recorded in `docs/changelog.md`; decisions that still bind the
code are indexed in `DECISIONS.md`.

Last completed work: a settings page shell reachable from the article list's
three-dots menu (2026-11-26). It shows four non-interactive placeholders — IA
model file, per-feed retention, background sync interval and appearance — with
an "Em breve" label; none has behavior yet. Earlier the same day, article
content and podcast chapter titles started sharing `domain/HtmlEntities`, so
both decode the same named and numeric entities. The suite has 613 JVM tests,
all passing, and the debug APK assembles.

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
- Settings page: three-dots menu entry, four "Em breve" rows, back and TalkBack.

## Not needed for most tasks

`docs/changelog.md` (history) and `LIMITATIONS.md` (grep it by topic instead
of reading it whole).
