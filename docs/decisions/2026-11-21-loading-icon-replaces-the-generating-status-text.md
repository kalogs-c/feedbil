# 2026-11-21 — Loading icon replaces the generating status text

**Status:** Active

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
