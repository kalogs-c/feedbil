# 2026-11-22 — Filter articles by feed

**Status:** Partly superseded by [Feed filter drawer replaces the dropdown](2026-11-22-feed-filter-drawer-replaces-the-dropdown.md) (UI only; the filter model still applies).

**Decision:** The combined article list can be narrowed to one feed. A
hamburger icon in the article-list top bar opens a filter drawer;
selecting a feed filters the list, and a banner below the top bar offers
a "Mostrar todos" action while a filter is active. The banner uses the
same shared surface as the refresh-failure banner and appears before it.
The filter lives only in
`ArticleListViewModel` memory (session-only). The existing three-dot
"Feeds" menu is unchanged.

Filtering itself is a domain concern: `ArticleFilter` is a sealed interface
in `domain/model` with `All` and `ByFeed(feedId)`; each variant owns a
`matches(ArticleListItem)` rule. The ViewModel keeps the unfiltered
`allArticles`, derives the visible `articles` through one `withFilter`
helper, and auto-clears a filter whose feed was deleted.

**Alternatives considered:**

1. Room query with a feed-id parameter (`observeAllWithFeed(feedId)`):
   filtering in SQL, but each future criterion needs another query or
   `@RawQuery`, and more Room test plumbing for a bounded list.
2. Repository-level filtered Flow: the same database work one layer up,
   with extra indirection for a purely in-memory selection.
3. Modal navigation drawer instead of a dropdown anchored to the icon:
   familiar pattern, but adds back handling and scaffolding for a simple
   list of names. Originally a dropdown; replaced later the same day by the
   user's explicit request — see [Feed filter drawer replaces the dropdown](2026-11-22-feed-filter-drawer-replaces-the-dropdown.md).
4. Persisting the filter across restarts: rejected for now; the user
   asked for a session-only filter.

**Rationale:** Retention already caps storage at 100 articles per feed, so
in-memory filtering is cheap and testable as a pure function. A new
criterion (for example, tags) needs one new `ArticleFilter` variant plus
its picker; storage, repositories, and the derivation pipeline stay
untouched. No schema, migration, or DAO change was needed.

**Consequences:** The filter resets when the article-list ViewModel is
recreated (process death or leaving/re-entering the destination). A stale
filter is cleared when its feed disappears. All 385 JVM tests pass and the
debug APK assembles; appearance, drawer behavior and TalkBack still need
the user's device check.
