# 2026-11-23 — Feed-provided article image as a detail-screen hero

**Status:** Active

**Decision:** An article stores one nullable, validated `imageUrl` from the
feed's per-item image fields and shows it as a hero on the article detail
screen, directly after the title/metadata row and before the AI summary and
feed content. The URL comes from rssparser's `RssItem.image`, which already
merges `itunes:image` on the item, `media:thumbnail`, `media:content`, image
enclosures, `<image>`/`<thumb>` and the first image URL in the description or
content. It passes through `HttpUrlValidator`, the same gate used for links,
inline images and audio, and is validated again where the screen loads it. No
channel-level art is used as a fallback. Storage
is a nullable `articles.imageUrl` column (schema v8, hand-written
`MIGRATION_7_8`); `ArticleRepository.store()` refreshes it for existing rows
just like `audioUrl`, so a later refresh backfills older articles. When the
hero URL equals the first inline image block, that block is dropped so the
picture is not shown twice. Loading stays on demand through Coil — no local
image storage and no new dependency.

**Alternatives considered (source):**

1. Per-item fields via `RssItem.image` (chosen) — no raw XML code; the pinned
   parser already normalizes all the common tags. Trade-off: any
   `media:content` URL is treated as an image (a video URL just fails to
   decode), and the first image in a description may be a tracking pixel.
2. Also fall back to channel art (`itunes:image` on `<channel>`, RSS `<image>`,
   Atom `<icon>`) — gives podcasts show art on every episode, but that is not
   episode-specific and the user rejected it for this step.
3. A namespace-aware raw XML extractor preferring `itunes:image` and
   image-typed `media:content` — avoids the two trade-offs above, but
   duplicates parser work and adds a parsing/test surface with no current
   need.

**Alternatives considered (placement):**

1. Below the title and metadata row (chosen, per the user) — the image follows
   the article identity without pushing the title down.
2. Above the title — was the initial recommendation, but the user prefers the
   title first.
3. Also as a thumbnail in the article list — more UI and test surface; not
   requested.

**Rationale:** The requested feed formats are already understood by the
existing parser, so the smallest reliable change is to persist the resulting
URL and render it with the image stack already in place. The metadata-refresh
path avoids the trap where inserts use `OnConflictStrategy.IGNORE` and
existing rows would otherwise never gain the new field.

**Consequences:** Podcasts that only publish show art at the channel level
show no hero image; this is recorded in `LIMITATIONS.md` along with the two
parser trade-offs and the online-only image behavior. Existing articles get a
hero after the next successful refresh, not immediately after the app update.
A failed image decode leaves an empty space rather than a broken-article
error, matching the existing inline-image policy. All 503 JVM tests pass and
the schema export `8.json` is added; manual device verification of the
hero layout is pending.
