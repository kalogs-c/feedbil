# 2026-11-28 — AI model configuration: Gemma download only, other models from local files

**Status:** Partly superseded — Gemma remains the only model offered on the
model-configuration page, but
[the 2026-11-29 D2 decision](2026-11-29-daily-recommendation-embedding-model-and-delivery.md)
adds a separate anonymous download for the daily-recommendation embedding model.

**Decision:** Settings gains a model-configuration page. Gemma 4 E2B remains
the only model the app downloads, through the existing anonymous Hugging Face
`resolve` URL and WorkManager download subsystem. Any other LiteRT-LM model is
imported by the user from a local `.litertlm` file with the Android file
picker; the app streams a copy into its private storage. One model is active at
a time, selected in SharedPreferences. Switching the active model clears all
cached article summaries, because text produced by one model must not be shown
as output of another.

**Alternatives considered:**

1. Paste a Hugging Face URL for any model and download it in-app — rejected:
   arbitrary files cannot be validated here, gated repos need an account, and
   it duplicates the download path for little benefit.
2. Both URL download and local import — rejected for now: local import alone
   covers the request without doubling validation and UI surface.
3. Keep summaries after a switch — rejected: `LIMITATIONS.md` already records
   that cached summaries would be stale after a model change.
4. Foreground-only import/download — rejected: the built-in download already
   has an approved background engine; local import is a quick file copy.

**Rationale:** The user wants a working model settings page without adding a
second download pipeline. Reusing the existing download row, notification
rationale and progress UI keeps the change small, while SAF import needs no
storage permission and never uploads article content. File validation stays
deliberately shallow (`.litertlm` extension, non-empty, recorded byte count):
LiteRT is the authority on whether a file is a usable model, and its typed
load errors already cover incompatible files.

**Consequences:** `ModelManager` owns two private files (the existing Gemma
file and one custom slot) plus the active selection; the summarizer reads the
active path and a revision key on each generation and recreates the native
engine when either changes, so re-importing into the same slot cannot reuse old
weights. Gemma is only activated after its transfer completes.
Article summaries are cleared by a DAO update, so no Room migration is needed.
The download button always activates Gemma, so a requested download cannot
leave a non-usable selection. Feature strings are pt-BR resources.
