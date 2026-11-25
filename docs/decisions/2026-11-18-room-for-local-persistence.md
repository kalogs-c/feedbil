# 2026-11-18 — Room for local persistence

**Status:** Active

**Decision:** Feeds and articles are stored in Room 2.8.5 (runtime plus
the KSP compiler) in the on-device database `feedbil.db`, version 1.
Repositories own all database access. `room-testing` is used for
storage tests and schemas are exported to `app/schemas`.

**Alternatives considered:**

1. SQLDelight — SQL-first with compile-checked queries and no
   annotation processing, but less conventional for an Android-only
   app and a different migration story for no MVP benefit.
2. Hand-written SQLite via `androidx.sqlite` — no codegen, but cursor
   mapping and the retention queries would be hand-rolled in several
   places.
3. JSON/DataStore files — trivial to start, but no querying or
   ordering; retention and duplicate detection become app logic and
   every write rewrites the whole file.

**Rationale:** Retention is a query problem ("expired by age" and "keep
the newest N"), and `@Transaction` lets an insert batch and the
following prune commit atomically. Room also gives observable queries
for Milestone 4 and migration tooling we must document anyway.

**Consequences:** The build gains its first annotation processor. KSP
2.3.1+ is required for AGP 9's built-in Kotlin; the project uses KSP
2.3.14 and verified the build on 2026-11-18.
