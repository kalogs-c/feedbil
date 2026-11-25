# 2026-11-19 — Navigation Compose with string routes

**Status:** Active

**Decision:** Screens are hosted by `FeedbilNavHost` using Navigation
Compose 2.10.2 and plain string routes: `feeds` and
`feedForm?feedId={feedId}`. ViewModels are created at the destination
with `viewModel { }` and explicit constructor arguments from
`AppContainer`.

**Alternatives considered:** A single `when` over enum state (fine for
two screens, but back handling, saved state, and future screens are
hand-rolled); type-safe routes with serializable argument classes
(cleaner at scale, but one optional `Long` does not justify the extra
ceremony yet).

**Rationale:** Two destinations, one optional argument, and a form that
serves both add and edit. String routes are the smallest thing that
works and are easy to replace later.

**Consequences:** The feed id travels as `LongType` with
`Feed.UNSAVED_ID` as default, so the same form covers add and edit. The
feed list is the start destination. Migrating to type-safe routes is
contained to `FeedbilNavHost`.
