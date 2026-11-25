# 2026-11-21 — Separate share prompt, streaming preview, and confirmation

**Status:** Active

**Decision:** There are now two on-device summary prompts. `buildForReading()`
keeps the existing ≤3-sentence summary shown on the article and cached in Room.
`buildForSharing()` asks for **one short, direct sentence of at most 15 words**
in pt-BR and runs with a **40-token** output cap (reading stays at 200).
`SummaryInput.maxOutputTokens` carries the cap into `ConversationConfig`.

AI sharing no longer reuses the reading summary. `shareWithAi()` generates a
separate short summary with the share prompt. Its result is kept only in the
article screen's memory (no Room column, no migration). The "Compartilhar com
resumo de IA" dropdown item has a right-aligned sparkles icon that becomes a
loading indicator while inference starts. The first streamed token opens a
read-only preview popup containing the exact text that will be sent
(`ShareTextBuilder.build`, i.e. short summary, blank line, source URL). The
"Compartilhar" button stays disabled until generation succeeds, then opens the
system chooser; "Cancelar" aborts generation. Normal sharing still opens the
chooser immediately with title + URL and never runs inference. A failed share
generation closes the preview and uses the existing fallback dialog.

This supersedes the M7 and 2026-11-21 "AI sharing reuses a cached summary"
parts of earlier decisions, including reuse of a hidden cached summary and the
share-triggered `generateSummary()` path.

**Alternatives considered (prompt/length):**

1. One shared prompt, then trim its text for sharing (smallest diff) — rejected:
   the user explicitly asked for two prompts, and truncating generated text can
   cut a sentence mid-thought.
2. Two sentences / ≤25 words — clearer but not as "straight to the point" as
   requested; 15 words with a 40-token cap was chosen.
3. Instruction only, no token cap — the prompt asks for 15 words but the model
   could still ramble within the old 200-token budget; a per-input cap makes the
   output contract enforceable.

**Alternatives considered (share summary lifecycle):**

1. Persist the share summary in a new Room column with a v3→v4 migration —
   keeps offline sharing on a reopened article, but adds a schema, migration and
   storage tests for a second cache. Rejected by the user.
2. Generate both summaries whenever the reading summary is generated — sharing
   is instant, but every reading action pays a second full inference on a ~2.59 GB
   model. Rejected.
3. Memory-only, generated on demand (chosen) — no schema change and no extra
   inference unless the user actually shares; the first share on a reopened
   article needs the model again.

**Alternatives considered (preview):**

1. Show a preview for both share actions — more consistent, but the user asked
   for it only on the AI path; normal share stays one tap.
2. Open the chooser immediately and show a separate informational popup — two
   surfaces for the same action and no confirmation step.
3. Editable preview — rejected; the user wants a read-only preview of the exact
   text that will be sent.

**Rationale:** The user wants shared text to be much shorter than the reading
summary, with two distinct prompts. Streaming the short summary into a
confirmation popup gives the same writing-feedback pattern as the reading card
and guarantees only finished text is sent, while a dedicated trailing icon on
the menu item explains the delay before the popup appears.

**Consequences:** `ArticleDetailUiState` gains `shareDraft`, `shareSummary`,
`shareLoading` and `showSharePreview`; a `shareJob` is held so Cancel and normal
share can abort inference, and a `shareGeneration` counter discards results from
a cancelled or superseded run. The chooser collector remains a one-shot RESUMED-only
flow, so a generation finishing in the background still cannot start an
activity. A cached reading summary no longer makes AI sharing work offline.
Manual device verification of the menu icon, streaming cadence, popup layout and
TalkBack behavior is pending.
