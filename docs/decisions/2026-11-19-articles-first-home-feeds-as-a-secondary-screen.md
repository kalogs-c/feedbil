# 2026-11-19 — Articles-first home, feeds as a secondary screen

**Status:** Active

**Decision:** The start destination is the combined article list. Feed
management stays on the existing `feeds` screen, reached through a top-bar
action and with a back arrow. Article rows are display-only in M4; opening
an article arrives with M5.

**Alternatives considered:**

1. Feeds-first (keep the M3 home and add a per-feed article screen) — a small
   change, but two taps to read, no combined inbox, and a redundant "source"
   column.
2. Bottom tabs for Articles and Feeds — discoverable but more navigation UI
   and duplicated top-level state for only two destinations.
3. Articles-first (chosen) — reader-first, matches the requirement to show the
   source/feed on each row, and needs no per-feed article screen.

**Rationale:** M4 is the first milestone where the user comes to read, not to
manage subscriptions. The feed list remains one tap away for management.

**Consequences:** The start destination changed; existing feed-list navigation
gained a back action; string routes made this change local to
`FeedbilNavHost`.
