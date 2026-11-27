# 2026-11-26 — Configurable global retention defaults

**Status:** Active

**Decision:** The two retention limits are user-configurable global defaults.
Days use the presets Desativado/7/14/30/60/90 and the article cap uses
Desativado/25/50/100/200/500; "Desativado" disables that rule. Defaults remain
7 days and 100 articles. Values live in SharedPreferences behind
`RetentionSettingsStore`. `ArticleRepository` resolves the effective limits at
prune time in one private `settingsForFeed()` seam: `pruneFeed()` calls it for
each refresh, and `pruneAll()` calls `pruneFeed()` for every feed at startup.
Saving a change takes effect on the next feed refresh or app startup; the
settings page shows an auto-dismissing note saying so.

**Alternatives considered:**

1. Per-feed limits now — needs a Room migration, feed-model changes and feed
   form UI; deferred by request.
2. A one-row Room settings table — consistent with other app data, but adds a
   migration and a DAO for two values.
3. A `forFeed(feedId)` provider today — an interface whose parameter is
   ignored now, which is speculative indirection.
4. Pruning immediately on save — stronger feedback but extra work and a
   confirmation dialog; the user chose next-refresh application.
5. Free numeric input — more flexible, but needs validation and more strings.

**Rationale:** The settings page is global, so one store is enough. Putting the
resolution in a single place keeps it from becoming a second source of truth
when per-feed overrides arrive later. Presets only expose valid values.

**Consequences:** If both limits are disabled, articles accumulate until a
feed or article is removed explicitly. Retention still runs only on refresh and
startup. Per-feed overrides should be added as nullable columns on `feeds`
with global fallback inside `settingsForFeed()`; pruning logic, DAO queries and
other callers should not need to change.
