# 2026-11-18 — Toolchain baseline confirmed; minSdk raised to 26

**Status:** Active

**Decision:** The Android Studio template toolchain is confirmed as-is,
with one active change: `minSdk` is raised from 24 to 26 (Android 8.0,
"Oreo"). Single `:app` module. AGP 9.5.1 with built-in Kotlin (no
separate `kotlin-android` plugin), `compileSdk`/`targetSdk` = 37, Java
11 source/target compatibility, Gradle 9.6 wrapper, Gradle daemon JVM
toolchain 25 with foojay auto-provisioning, configuration cache,
`kotlin.code.style=official`. Build/tests/launch verified on Windows
(see Milestone 1 in `ROADMAP.md`).

**Alternatives considered (minSdk):**

1. Keep 24: widest reach, but `java.time` (needed for RSS publication
   dates) requires API 26 or core-library desugaring.
2. 28+: more modern APIs, but no need for an RSS reader, and cuts real
   users for no benefit.
3. **26 (chosen):** native `java.time` with zero desugaring setup;
   Android 7.x is <2% of devices in 2026.

**Alternatives considered (project structure):** multi-module (`:core`,
`:data`, `:ui`) — stronger isolation, but wiring/config overhead with
no MVP payoff; boundaries can be extracted later. Single module kept.

**Rationale:** The template builds and runs on the target Windows
machine; each change from it adds maintenance without MVP benefit. minSdk
26 is the one change with a concrete payoff (date-time parsing).
