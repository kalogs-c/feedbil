# 2026-11-29 — D10: summary-model availability for recommendations

**Status:** Active

**Decision:** A daily recommendation is skipped when the Gemma 4 E2B summary
model file is absent or fails to load. The app never starts a silent ~2.6 GB
download for this feature. The user can install the model from an article
screen, and a later daily run resumes normally.

**Alternatives considered:**

1. Silently download the large model in the background — rejected: data and
   battery cost without consent, and the model is not needed for reading or
   feed features.
2. Fall back to a non-AI explanation — rejected: D6 requires honest generated
   content or no notification.

**Rationale:** The model is already installable through the approved model
configuration flow. Reusing that choice avoids duplicating delivery and keeps
the daily worker small and offline-friendly.

**Consequences:** Step 8 must check model availability before generating an
explanation and treat unavailability as a typed skip, not a failure that
retries aggressively. The embedding model is independent and may still be
downloaded by D3's enablement flow on days when the summary model is absent.
