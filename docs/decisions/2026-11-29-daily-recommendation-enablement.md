# 2026-11-29 — D3: daily recommendation enablement

**Status:** Active

**Decision:** The feature is opt-in from a "Recomendação diária" entry on the
Settings page, modeled after background sync: a detail page with a single on/off
switch for now, with hour(s) customization reserved for a later change. Turning
it on shows a one-time pt-BR rationale, requests `POST_NOTIFICATIONS` on API 33+,
persists the choice and starts the anonymous ~165 MB embedding-model download. A
denial is persisted so the app never re-prompts; if the user grants the
permission later in system settings, the switch can be turned on. Turning the
feature off only persists the off state — Step 10 will own scheduling. The
~2.6 GB summary model is never started here (D10).

**Alternatives considered:**

1. Default-on with a launch rationale dialog — rejected: weaker consent for a
   background download plus daily notifications, and no clear place to add the
   future hour setting.
2. A menu item in the article-list overflow menu — rejected by the user:
   Settings is the established home for background behavior.
3. Permission-gated scheduling with no enablement UI — rejected: no visible
   consent or status for the user.

**Rationale:** D2 requires explicit enablement before the embedding-model
download, and the user chose the Settings pattern already used for background
sync. Keeping the model as a small, additive settings key makes future hour
customization cheap without building unused UI now.

**Consequences:** Step 10 must gate its WorkManager chain on the persisted
enabled flag and replace the temporary app-start trigger. A user-provided
embedding-model file fallback (deferred from D2) is still not implemented; if
the anonymous download is unavailable the feature stays enabled but ranking
has no vectors and the day is skipped. Notification permission denial leaves
the feature disabled with a snackbar and no repeated prompts.
