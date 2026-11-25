# 2026-11-21 — Group the article list by date with sticky headers and cards

**Status:** Active

**Decision:** The combined article list is rendered as day sections. A pure
helper in `ui/common/ArticleDateGroups.kt` buckets the already date-ordered
`List<ArticleListItem>` by local calendar date and returns a label type
(`Today`, `Yesterday`, `Weekday(DayOfWeek)`). `ArticleListScreen` maps that
type to pt-BR string resources and renders each section as a sticky header
above a rounded `surfaceContainerLow` card with that day's rows. "Hoje" and
"Ontem" cover the first two days, older days use short weekday names
("Segunda"…"Domingo"), and dates after "now" are clamped to today.

**Alternatives considered (placement):**

1. Pure UI helper over the repository's ordered flow (chosen) — no ViewModel,
   DAO, or schema change; deterministic JVM tests; consistent with the existing
   `ArticleDateFormatter`.
2. Expose grouped state from `ArticleListViewModel` — would change
   `ArticleListUiState` and its tests without changing behavior.
3. Group in Room — the query is already sorted and labels are a presentation
   concern, so this would add SQL complexity for no benefit.

**Alternatives considered (labels):** short weekday names (chosen, per the
user) matching the requested example; three-letter abbreviations (less natural
in pt-BR); full names like "Segunda-feira" (too long for a section header).

**Alternatives considered (layout):** sticky header plus a rounded card per
day (chosen, per the user) is closest to the requested Nubank style; sticky
headers only would keep the existing flat rows/dividers with a much smaller
diff but no card look; cards with non-sticky headers are simpler but lose the
pinned day context while scrolling.

**Alternatives considered (row subtitle):** keep the full feed/date string
(chosen, per the user), preserving the hour and existing behavior; drop the
date and show only the feed name, which is cleaner but silently removes
information already on screen.

**Rationale:** The request is purely a presentation change. Deriving groups
from the existing flow keeps storage and state untouched and makes the date
rules testable on the JVM without Android resources. The 7-day retention rule
means at most about seven sections, with each weekday appearing at most once,
so short weekday labels stay unambiguous.

**Consequences:** `stickyHeader` is a stable member of `LazyListScope` in the
resolved Compose version, so no dependency or opt-in was added.
`ArticleListScreen` gains optional `now`/`zoneId` parameters as a test seam
(defaulting to the current instant and device zone), matching
`formatDateTime`. A day's rows are composed together in one card, so the list
is lazy per group rather than per row. Because labels are computed during
composition, an app left open across local midnight keeps the old labels until
the list recomposes (for example after a refresh). New pt-BR strings cover
"Hoje", "Ontem" and the seven weekdays. Visual pinning and card appearance need
a manual device check; JVM tests cover the grouping rules and the displayed
headers.
