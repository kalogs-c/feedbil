# 2026-11-18 — Domain models separate from Room entities

**Status:** Active

**Decision:** `domain/model` holds plain `Feed` and `Article` classes;
Room entities live in `data/local/entity` with small extension-function
mappers. Repositories expose domain types only.

**Alternatives considered:** Exposing entities directly — fewer files,
but Room annotations would leak into UI, AI, and parsing code, and the
storage shape would become the app's model.

**Rationale:** Milestone 4's parser needs a storage-free target, and
storage details (indexes, nullability of `lastReadAt`, etc.) should not
dictate the UI model. Two classes and two mappers are cheap now.

**Consequences:** Mapping must be updated whenever the schema changes.
