# 2026-11-22 — Tag management pages

**Status:** Active

**Decision:** The article-list three-dots menu gains a "Tags" item directly
under "Feeds". It opens a tags page with a live-search/add row shared with the
feed form's tag picker (`TagSearchField`), a row per tag with its colour dot,
and a trailing X that asks for confirmation before deleting the tag and its
feed assignments. Tapping a tag opens an edit page with the name field, an HSV
colour picker and an explicit "Salvar" button. Colour is edited with three
Material sliders (hue 0–360°, saturation and value 0–100%) plus a preview and
hex text; the pure conversions live beside `tagColorFromHex`. An "Anexar a
feeds" text button (primary text, trailing primary Add icon) opens a dialog on
the same page with a checkbox per feed; each toggle is written immediately and
writes are serialized so rapid toggles cannot land out of order. No Room
migration was needed: schema v6's `tags`/`feed_tags` tables already carry the
name and `#RRGGBB` colour, and only new DAO queries and repository methods
were added.

**Alternatives considered (colour picker):**

1. HSV sliders with a live preview (chosen) — any colour is reachable, no new
   dependency, and standard sliders are accessible to TalkBack.
2. Saturation/value square plus hue slider — nicer visual picker, but custom
   drag handling and extra accessibility work for little MVP value.
3. Third-party Compose colour-picker library — less code, but a new dependency
   that needs approval and may need R8 rules.

**Alternatives considered (feed attachment):**

1. Dialog on the edit page with instant toggles (chosen, per the user) — no new
   route, and the selection is visible next to the other tag fields.
2. Dedicated tag-to-feeds page — more room for many feeds, but an extra route
   for a short checkbox list.
3. Local selection applied on Save — fewer writes, but the user asked for
   toggles, and a separate save step would be easy to forget.

**Alternatives considered (delete):**

1. Confirmation dialog (chosen) — consistent with feed deletion; the message
   explains that feed links are removed but feeds and articles stay.
2. Delete on the X tap — faster, but an accidental tap silently unlinks the
   tag from every feed.

**Rationale:** Tags were already global Room rows with feed assignments, so
management screens are a UI and repository extension rather than a new model.
Sharing the search/add row keeps the feed form and tags page consistent. A dot
outline was added to `TagChip` so user-chosen black or mint stays visible on
the OLED background.

**Consequences:** New tags still get a random palette colour; only the edit
page can change it. HSV is the editor's source of truth so grey and black keep
their hue when a slider moves; the Colour is derived only for preview and
saving. The row's X button is a sibling of the clickable region so a delete
tap cannot also open the editor. The feed picker loads feeds once when the
page opens. Deleting a selected tag now clears it from the session-only
article filter. No new dependency or schema version; manual device
verification of the new pages is pending.
