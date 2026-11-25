# 2026-11-22 — Tags: model, storage, colour, and article filter

**Status:** Partly superseded by [Tag edit: keep the assigned colour, no picker](2026-11-22-tag-edit-keep-the-assigned-colour-no-picker.md): the tag edit page no longer offers colour editing.

**Decision:** A tag is a global label with a name and one colour. Room schema
v6 adds `tags` (`id`, `name TEXT NOT NULL COLLATE NOCASE`, `color`, with a
unique name index) and `feed_tags` (feed/tag pair, both foreign keys cascading).
`TagRepository` owns the list, creates tags on demand (case-insensitive reuse),
and replaces a feed's whole selection in one transaction. A new tag's colour is
chosen randomly from a fixed palette of eight OLED-friendly colours, preferring
colours not yet in use; the palette excludes true black (invisible on the black
background) and the primary mint (reserved to mark a selected chip). Names are
trimmed and capped at 40 characters.

The feed form shows a tag picker above the name field in both the add name step
and the edit screen: a live-search input, an add button, and pill chips with a
colour dot, border, and primary fill when selected. The article list gains a
filter icon **next to** refresh (refresh is not replaced); it toggles an
accordion of the same chips below the top bar. Selecting tags narrows the list
with AND semantics. The first tag press cancels a feed filter, and picking a
feed in the drawer cancels the tag selection, so only one criterion is active.
Both the accordion state and the tag selection are session-only.

**Alternatives considered (storage):**

1. Room tables (chosen) — feeds share one tag registry, names are searchable,
   and the join table gives the article query a clean `@Relation`.
2. A serialized tag-name column on `feeds` — no migration beyond one column,
   but no global identity, no case-insensitive reuse, and fragile filtering.

**Alternatives considered (colour):**

1. Random palette choice, excluding black and primary (chosen, per the user) —
   no extra UI and dots remain visible and distinct; reuse is allowed once all
   eight colours are taken.
2. A palette picker beside the add button — explicit choice, but more UI and
   state for a first version where the user asked only for a name input.
3. Fixed colour per tag name hash — deterministic, but not the requested random
   assignment and prone to duplicate colours.

**Alternatives considered (filter data):**

1. Tags on `ArticleListItem` through a Room `@Relation` (chosen, per the user) —
   `ArticleFilter.ByTags` stays a pure predicate like `ByFeed`, and tag edits
   re-emit the observed list. A few test fixtures gained a defaulted field.
2. A separate feed-to-tags map in the ViewModel — smaller change to the list
   model, but filtering would depend on two synchronized flows.

**Alternatives considered (filter combination):** combining a feed filter with
tags using AND (rejected) — the user asked that the first tag cancel the feed
filter; clearing tags when a feed is picked makes the rule symmetric.

**Rationale:** Tags are local data created from the feed form and reused across
feeds, so the database is the authority. The palette and uniqueness rules keep
generated tags legible without adding a colour-management screen. The filter
reuses the `ArticleFilter` seam added for feed filtering, so storage,
repositories, and the derivation pipeline need no new query.

**Consequences:** Creating a tag writes it immediately, so abandoning the feed
form can leave an unused tag. A failed tag assignment on feed save is silent —
the feed is still saved and the selection can be edited later. Tag colours are
not user-editable yet; changing the palette changes only future tags. The
accordion and selection reset when the article-list ViewModel is recreated.
The Room `@Relation` query is annotated `@Transaction` so rows and their tags
come from one snapshot. Manual device verification of the picker, accordion,
and TalkBack is pending.
