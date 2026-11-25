# 2026-11-18 — Migrations: exported schemas, no destructive fallback

**Status:** Active

**Decision:** Room exports schemas to `app/schemas` via the KSP
`room.schemaLocation` argument, and version 1 is committed. Every
version bump ships a hand-written migration. There is no
`fallbackToDestructiveMigration()`.

**Alternatives considered:** Destructive fallback during development
(faster, but a released build would silently delete the user's feeds),
and Room auto-migrations (useful later, but they cannot express every
change and are not needed for version 1).

**Rationale:** Losing local-only data is unrecoverable — there is no
account or backup to restore from — so failing loudly is preferable.

**Consequences:** Schema JSON files are reviewed like code. Milestone 4's
`lastFetchedAt` column will exercise the first real migration.
