# 2026-11-19 — Cleartext HTTP feeds are allowed

**Status:** Active

**Decision:** The manifest enables a network security config with
`cleartextTrafficPermitted="true"`, so `http://` feeds work.

**Alternatives considered:** HTTPS-only — safer, but many blogs are
still served over plain HTTP and would simply fail to add; allowing
cleartext app-wide (the manifest default on old target SDKs, but not on
modern ones) — same effect without an explicit, documented file.

**Rationale:** The MVP reads public feeds the user explicitly chooses;
blocking `http` would reject valid feeds with an error the user cannot
fix. The setting is declared in one file
(`res/xml/network_security_config.xml`) instead of relying on a
deprecated manifest default.

**Consequences:** Feed requests may travel unencrypted. No app data
other than the feed request is sent. Recorded in `LIMITATIONS.md`.
