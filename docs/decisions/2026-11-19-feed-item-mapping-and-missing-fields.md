# 2026-11-19 — Feed item mapping and missing fields

**Status:** Active

**Decision:** An entry is stored only when it has a non-blank `link`. Trimmed
blank values become `null`; titles are never derived from the URL or the
description. A missing title renders as the localized "Sem título". Dates are
parsed from RFC 1123/RFC 822 and ISO 8601; unparseable or missing dates use the
observation time as already decided. HTML is stored as supplied and rendered
as plain text in the list.

**Alternatives considered:** Use the link as a title, derive a title from the
description, drop undated entries, or format dates with the device locale.

**Rationale:** "Never invent article data" is a product constraint; the
placeholder is explicitly a UI label, not feed data. Accepted date formats
cover the RSS and Atom variants seen in the fixtures without a date library.

**Consequences:** Some feeds legitimately show "Sem título". HTML sanitization
and full-text rendering are deferred to M5. Dates use pt-BR `dd/MM/yyyy, HH:mm`
in the device time zone, matching the app's fixed UI language.
