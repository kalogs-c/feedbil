# 2026-11-29 — D6: failed recommendation explanation

**Status:** Active

**Decision:** If an honest on-device explanation cannot be produced — missing
article content, absent model, empty output, overlong output or inference
failure — the daily run produces **no notification** for that day.

**Alternatives considered:**

1. A generic, non-AI pt-BR line — rejected: it would be presented as an AI
   explanation when it is not, and the product explicitly forbids misleading
   notifications.
2. The article title as the body — rejected: it looks like a verified claim and
   adds no explanation.

**Rationale:** The notification's value is the generated reason why an article
may interest the reader. Without it there is nothing honest to show. Skipping
is a typed outcome, not an error path that nags the user.

**Consequences:** Step 7's explanation builder must return a typed skip for
empty/failed results, and Step 9 must never post a blank body. A skipped day
does not consume the recommendation slot; later days can try again.
