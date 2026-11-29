# 2026-11-28 — Pull-to-refresh replaces the top-bar refresh button

**Status:** Active. Supersedes the "explicit top-bar action" and "no
pull-to-refresh" clauses of [Refresh triggers: launch plus manual, no
background](2026-11-19-refresh-triggers-launch-plus-manual-no-background.md).
Launch and background-sync rules are unchanged.

**Decision:** The article list's manual refresh is triggered by pulling down on
the list, using Material3's `PullToRefreshBox` from the existing Compose BOM.
The top-bar refresh icon is removed. An "Atualizar" item in the existing
overflow menu keeps an accessible tap path and is disabled while refreshing.
The gesture applies only where the
article list is shown; empty, loading and error states keep their existing
buttons. All refresh logic (`ArticleListViewModel.refresh` →
`FeedRefreshService.refreshAll`) is unchanged.

**Alternatives considered:**

1. Keep the top-bar icon — familiar but not the interaction the user wants.
2. Gesture with no alternative — rejected because Material3's documentation
   recommends an accessible trigger, and TalkBack users cannot rely on a swipe.
3. A custom or Accompanist gesture — rejected because the Material3 component
   is already available and needs no new dependency.

**Rationale:** Pull-to-refresh is the modern, discoverable pattern for a
scrollable list. Reusing the existing callback and the existing string resource
keeps the change presentation-only apart from the trigger itself; the overflow
entry preserves accessibility.

**Consequences:** The old decision's top-bar/no-pull-to-refresh clauses must not
be implemented. Robolectric covers the gesture threshold and the menu fallback,
but swipe feel and TalkBack behavior still need device verification.
