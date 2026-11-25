# 2026-11-18 — Storage tests on the JVM with Robolectric

**Status:** Active

**Decision:** DAO, repository, and retention behavior are tested with
Robolectric 4.18.1 and in-memory Room in `testDebugUnitTest`. A
file-backed database test closes and reopens the database to prove data
survives a restart. No instrumented database tests are added for now.

**Alternatives considered:** Instrumented `androidTest` only — real
SQLite, but the documented default test command would not cover storage
and every run would need a device. Running both — more confidence, more
setup, duplicated coverage.

**Rationale:** The tests the roadmap requires (retention, duplicates,
relations) run in the default command and stay deterministic.

**Consequences:** The first test run downloads Robolectric's Android
simulator jars. Tests follow the project's `targetSdk` (currently 37);
if a future SDK is not yet supported by Robolectric, pin
`@Config(sdk = [...])`.
