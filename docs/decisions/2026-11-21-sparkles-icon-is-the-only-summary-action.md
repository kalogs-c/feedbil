# 2026-11-21 — Sparkles icon is the only summary action

**Status:** Active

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
