# 2026-11-22 — Unread chip in the tag filter

**Status:** Active

**Decision:** The tag accordion always starts with a fixed "Não vistos" chip.
"Unread" means the user has never opened the article (`lastReadAt == null`), not
that reading was completed. The chip's dot is plain white while inactive and
switches to `onPrimary` on the primary fill so it stays visible when selected.
The chip is always present, even when no tags exist, so the accordion is never
empty. Unread is the **only** criterion that may combine with a feed filter:
"Não vistos + TechFeed" shows unread articles from that feed, and "Não vistos +
Tech" shows unread articles from feeds tagged Tech. Ordinary tags remain
mutually exclusive with a feed — picking a feed clears tags, and picking a tag
clears the feed. "Todos os artigos" and "Mostrar todos" clear everything.

A later refinement replaced the sealed `ArticleFilter` variants with one
`ArticleFilter(feedId, tagIds, unreadOnly)` value object. All fields are
independent AND criteria; a `require` guard forbids feed+tags. Chip and drawer
selection are derived from this single filter, so the ViewModel no longer keeps
duplicate `selectedTagIds`, `unreadOnly` or `activeFilter` copies. Each user
action is a one-line filter transformation: feed selection keeps unread, tag
selection keeps unread but drops the feed, and toggling unread keeps everything
else. Deleting a filtered feed becomes `copy(feedId = null)`, preserving unread.

**Alternatives considered (filter model):**

1. Flags on the `ByFeed`/`ByTags` variants (tried, then rejected) — small diff,
   but duplicated the unread flag and predicate across two misleadingly named
   variants; the user asked for a non-hacky solution.
2. A single value object with optional fields (chosen) — one predicate, no
   variant casting in the UI, and exclusivity expressed as a ViewModel policy
   with a domain guard for the invalid combination.
3. A `Set<Criterion>` hierarchy — more extensible, but more machinery than the
   three criteria in the MVP need.

**Alternatives considered (appearance):**

1. White dot, primary fill when active (chosen, per the user) — consistent with
   selected tag chips; the dot darkens on the mint fill for contrast.
2. Always primary-filled — less consistent with the tag chips and ambiguous
   between active and inactive states.

**Rationale:** The user asked for the chip at the start of the tag filter, then
clarified that only it may combine with a per-feed filter. The observed list
already contains `lastReadAt`, so marking an article read re-emits the list and
removes it from the filtered result without a new query.

**Consequences:** The "Nenhuma tag ainda" placeholder and its string were
removed because the chip is always shown. Each supported combination has its
own banner label and empty state. The filter is session-only, like the feed and
tag filters. Adding a future criterion now means a field plus its picker, not a
new variant and a set of UI casts.
