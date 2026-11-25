# 2026-11-22 — Tag edit: keep the assigned colour, no picker

**Status:** Active

**Decision:** The tag edit page no longer offers colour editing. The HSV
sliders, preview and hex text are removed; the page shows only the name field,
the "Anexar a feeds" row and "Salvar", with the attach row above Save. A tag
keeps the random palette colour it was created with. `TagRepository.update` is
rename-only and rewrites the stored colour instead of accepting one from the UI.
The now-unreachable `INVALID_COLOR` error, the HSV conversion helpers and their
tests, and the unused colour strings were deleted. This supersedes the colour
picker decision in the [Tag management pages](2026-11-22-tag-management-pages.md) entry.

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
