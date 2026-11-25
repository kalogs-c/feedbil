# 2026-11-19 — Persist the last successful fetch time

**Status:** Active

**Decision:** `feeds.lastFetchedAt` is a nullable `INTEGER` added in schema
v2 with a hand-written `MIGRATION_1_2`. It is set after a successful refresh
or after initial articles are stored on add/URL change. Existing feeds start
as `null`. The feed list displays "Nunca atualizado" or "Atualizado em …".

**Alternatives considered:** In-memory-only state (lost on restart), a
separate metadata table (more schema for one value), and DataStore (a new
dependency and two sources of truth).

**Rationale:** Staleness must survive restarts for users to judge whether a
feed is still working, and a future background trigger needs persisted state.
The migration path is exercised and tested now rather than under time pressure
later.

**Consequences:** Schema 1 and 2 JSON files are committed; destructive
fallback remains forbidden. Per-feed failures are still session-only, so after
a restart a long-failing feed is visible only through an old `lastFetchedAt`.
