# 2026-11-22 — Feed filter drawer replaces the dropdown

**Status:** Active

**Decision:** The hamburger opens a Material 3 `ModalNavigationDrawer`
sliding in from the left, instead of the small dropdown. The drawer is a
bare list: "Todos os artigos" first (clears the filter), then one item per
saved feed. Each item shows its unread count as a trailing badge, hidden
when the count is zero; "Todos os artigos" shows the total. Selecting an
item applies the filter and closes the drawer. Edge-swipe opening and
closing stay enabled by default, and `ModalDrawerSheet(drawerState)`
handles system back.

**Alternatives considered:** keeping the dropdown (smaller change, but the
user asked for the familiar sliding session); a permanent drawer (always
uses horizontal space, wrong for a phone); a custom gesture detector
(unnecessary — Material 3 already provides edge swipe, scrim and back).

**Rationale:** No new dependency is needed; the drawer matches user
expectations and the unread counts are derived in memory from the article
list already observed by the ViewModel, so there is no schema or query
change. Counts follow refreshed and read-state changes automatically.

**Visual refinements (2026-11-22):** The sheet takes 80% of the screen
width, leaving a scrim strip whose tap dismisses the drawer. The
`fillMaxWidth` fraction intentionally overrides Material 3's default 360 dp
sheet cap so the same proportion holds on wider screens; a custom sheet
was unnecessary. The selected item has no filled container: only
its text turns primary, while badges keep the neutral colour. The list
begins one TopAppBar height (64 dp) down so its first row aligns with the
article list below the app bar.

**Consequences:** The drawer's content stays in the semantics tree while
closed but is not placed, so UI tests must scope assertions to visible
nodes. Focus returns to the hamburger after any drawer session closes —
including swipe-opened ones — following the Material 3 sample.
Swipe feel, scrim and TalkBack still need a device check; Robolectric
tests cover opening, selection, badges, close-on-select and many-feed
scrolling only.
