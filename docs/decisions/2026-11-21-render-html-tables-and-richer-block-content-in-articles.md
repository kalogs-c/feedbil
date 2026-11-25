# 2026-11-21 — Render HTML tables and richer block content in articles

**Status:** Active

**Decision:** The article renderer gains real tables and a few structural HTML
elements. `ArticleContentFormatter` is extended with `ArticleBlock.Heading`,
`ListItem`, `Quote` and `Table` alongside the existing `Paragraph` and `Image`.
The table model is `Table(caption, rows)`, with `Row(cells, isHeader)` and
`Cell(text, isHeader)`; the parser recognises `table`, `thead`, `tbody`, `tfoot`,
`tr`, `th`, `td` and `caption`, keeping `<th>` as a styled header cell and the
same inline formatting and safe-link rules used in paragraphs. In Compose,
tables render as aligned rows and columns with wrapping text and a horizontal
scroll container for wide tables; headings get level-based type, list items get
a bullet or number, and blockquotes get distinct styling. Cells carry semantics
so TalkBack can announce them.

`colspan`/`rowspan` and nested tables are **not** supported in this first
version; such markup renders as ordinary cells, and nested tables are flattened
into cell text. `SummaryInputBuilder` uses a shared `ArticleBlock.plainText()`
so the new blocks' text still reaches on-device summaries.

This implements the "Render HTML tables in article content" item in the
post-MVP proposals section of `ROADMAP.md`.

**Alternatives considered (renderer):**

1. Extend the existing pure-Kotlin formatter and render blocks in Compose
   (chosen) — no new dependency, the security-relevant parser stays on the JVM
   and directly unit-testable, and it is consistent with the M5 decision.
2. A locked-down `WebView` for table HTML — would render `colspan`/`rowspan`
   natively, but reverses the M5 rejection (heavy, memory-hungry, hard to unit
   test), mixes two renderers, and reintroduces a security-config burden.
3. A third-party HTML library (Jsoup or a Compose HTML renderer) — more robust
   on messy markup, but a new dependency carries a real Kotlin-metadata version
   risk in this project and sanitisation would still be ours.

**Alternatives considered (table scope):**

1. Baseline subset (chosen) — structural tags, header cells, inline formatting,
   wrapping, horizontal scroll.
2. Include `colspan`/`rowspan` — full grid occupancy calculation and a custom
   Compose `Layout`. The user chose to defer it as the largest source of
   complexity and test surface.

**Rationale:** Tables currently break because `td`/`th` are not recognised, so
all cell text is collapsed into one paragraph with no structure — the user
reported this from real feeds. The baseline subset fixes the common case with
bounded work; merge-cell support can be added later without changing the block
model's text representation.

**Consequences:** New block types are added to a sealed interface, so every
`when` over `ArticleBlock` must be updated (`ArticleBlocks`,
`SummaryInputBuilder`, tests). Ignoring span attributes means a cell that relies
on them may look misaligned but its text is still shown and never invented.
Wide tables scroll horizontally instead of shrinking text below readability.
Tables are capped at 50 rows and 20 columns per row to bound layout work; images
inside a table are dropped to preserve the grid. Visual layout and TalkBack
behaviour require a manual device check.
