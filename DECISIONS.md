# Decisions

Approved technical decisions, grouped by topic. One file per decision in
`docs/decisions/`; each file carries the decision, the alternatives
considered, the rationale and the consequences.

Read only the entries a task depends on. Entries marked as superseded are
kept for history and must not be implemented.

## Product scope and visual direction

- [Always-dark OLED theme](docs/decisions/2026-11-18-always-dark-oled-theme.md) — 2026-11-18
- [OLED-first Vantage theme adaptation](docs/decisions/2026-11-30-vantage-theme-adaptation.md) — 2026-11-30
- [Articles-first home, feeds as a secondary screen](docs/decisions/2026-11-19-articles-first-home-feeds-as-a-secondary-screen.md) — 2026-11-19
- [Feedbil launcher icon replaces the template placeholder](docs/decisions/2026-11-19-feedbil-launcher-icon-replaces-the-template-placeholder.md) — 2026-11-19
- [Complete the dark palette as a single source of truth](docs/decisions/2026-11-21-complete-the-dark-palette-as-a-single-source-of-truth.md) — 2026-11-21 — **partly superseded** (palette values; see 2026-11-30)
- [Group the article list by date with sticky headers and cards](docs/decisions/2026-11-21-group-the-article-list-by-date-with-sticky-headers-and-cards.md) — 2026-11-21

## Architecture and toolchain

- [Toolchain baseline confirmed; minSdk raised to 26](docs/decisions/2026-11-18-toolchain-baseline-confirmed-minsdk-raised-to-26.md) — 2026-11-18
- [Light layered architecture, manual construction (no DI)](docs/decisions/2026-11-18-light-layered-architecture-manual-construction-no-di.md) — 2026-11-18
- [Room for local persistence](docs/decisions/2026-11-18-room-for-local-persistence.md) — 2026-11-18
- [Domain models separate from Room entities](docs/decisions/2026-11-18-domain-models-separate-from-room-entities.md) — 2026-11-18
- [Migrations: exported schemas, no destructive fallback](docs/decisions/2026-11-18-migrations-exported-schemas-no-destructive-fallback.md) — 2026-11-18

## Storage, identity and retention

- [Article identity and duplicate detection](docs/decisions/2026-11-18-article-identity-and-duplicate-detection.md) — 2026-11-18 — **partly superseded** (see file)
- [Publication date policy](docs/decisions/2026-11-18-publication-date-policy.md) — 2026-11-18
- [Read tracking and unread-first retention (scope addition)](docs/decisions/2026-11-18-read-tracking-and-unread-first-retention-scope-addition.md) — 2026-11-18 — **partly superseded** (count-trim ordering; see file)
- [Retention count trim is date-only](docs/decisions/2026-11-30-retention-count-trim-date-only.md) — 2026-11-30
- [Persist the last successful fetch time](docs/decisions/2026-11-19-persist-the-last-successful-fetch-time.md) — 2026-11-19
- [Article identity: guid first, link fallback, linkless entries stored](docs/decisions/2026-11-23-article-identity-guid-first-link-fallback-linkless-entries-stored.md) — 2026-11-23
- [Configurable global retention defaults](docs/decisions/2026-11-26-configurable-global-retention-defaults.md) — 2026-11-26

## Feeds, fetching and mapping

- [RSS/Atom parsing with rssparser 6.1.2](docs/decisions/2026-11-19-rss-atom-parsing-with-rssparser-6-1-2.md) — 2026-11-19
- [One OkHttp client for all feed requests](docs/decisions/2026-11-19-one-okhttp-client-for-all-feed-requests.md) — 2026-11-19
- [Strict add-feed validation before saving](docs/decisions/2026-11-19-strict-add-feed-validation-before-saving.md) — 2026-11-19
- [Cleartext HTTP feeds are allowed](docs/decisions/2026-11-19-cleartext-http-feeds-are-allowed.md) — 2026-11-19
- [Refresh triggers: launch plus manual, no background](docs/decisions/2026-11-19-refresh-triggers-launch-plus-manual-no-background.md) — 2026-11-19 — **partly superseded** (see file)
- [Pull-to-refresh replaces the top-bar refresh button](docs/decisions/2026-11-28-pull-to-refresh-replaces-top-bar-refresh.md) — 2026-11-28
- [Store initial articles on add and URL change](docs/decisions/2026-11-19-store-initial-articles-on-add-and-url-change.md) — 2026-11-19
- [Feed item mapping and missing fields](docs/decisions/2026-11-19-feed-item-mapping-and-missing-fields.md) — 2026-11-19
- [Refresh orchestration, concurrency, and failure UX](docs/decisions/2026-11-19-refresh-orchestration-concurrency-and-failure-ux.md) — 2026-11-19
- [Combined article query and ordering](docs/decisions/2026-11-19-combined-article-query-and-ordering.md) — 2026-11-19
- [Two-step add-feed flow](docs/decisions/2026-11-20-two-step-add-feed-flow.md) — 2026-11-20
- [Periodic background feed sync](docs/decisions/2026-11-28-periodic-background-feed-sync.md) — 2026-11-28 — **partly superseded** (see file)
- [Skip launch refresh when background sync is enabled](docs/decisions/2026-11-28-skip-launch-refresh-when-background-sync-enabled.md) — 2026-11-28
- [Battery warning when enabling background sync](docs/decisions/2026-11-29-background-sync-battery-warning.md) — 2026-11-29

## Article rendering

- [Article content rendering: Compose + Coil, images online-only](docs/decisions/2026-11-19-article-content-rendering-compose-coil-images-online-only.md) — 2026-11-19
- [Render HTML tables and richer block content in articles](docs/decisions/2026-11-21-render-html-tables-and-richer-block-content-in-articles.md) — 2026-11-21
- [Feed-provided article image as a detail-screen hero](docs/decisions/2026-11-23-feed-provided-article-image-as-a-detail-screen-hero.md) — 2026-11-23

## Navigation

- [Navigation Compose with string routes](docs/decisions/2026-11-19-navigation-compose-with-string-routes.md) — 2026-11-19
- [Links open in the external browser](docs/decisions/2026-11-19-links-open-in-the-external-browser.md) — 2026-11-19

## On-device AI summaries

- [On-device AI: LiteRT-LM 0.16.1, public Gemma 4 E2B, in-app download](docs/decisions/2026-11-19-on-device-ai-litert-lm-0-16-1-public-gemma-4-e2b-in-app-download.md) — 2026-11-19 — **partly superseded** (runtime pin only; superseded by D1 below; Gemma download broadened by D2)
- [Persist AI summaries as an article cache](docs/decisions/2026-11-21-persist-ai-summaries-as-an-article-cache.md) — 2026-11-21 — **partly superseded** (see file)
- [AI model configuration: Gemma download, local file import, summary clearing](docs/decisions/2026-11-28-ai-model-configuration.md) — 2026-11-28 — **partly superseded** (embedding download added by D2)
- [Stream AI summaries as the model writes them](docs/decisions/2026-11-21-stream-ai-summaries-as-the-model-writes-them.md) — 2026-11-21
- [Sparkles icon is the only summary action](docs/decisions/2026-11-21-sparkles-icon-is-the-only-summary-action.md) — 2026-11-21
- [Loading icon replaces the generating status text](docs/decisions/2026-11-21-loading-icon-replaces-the-generating-status-text.md) — 2026-11-21

## Sharing

- [Milestone 7: sharing](docs/decisions/2026-11-19-milestone-7-sharing.md) — 2026-11-19 — **partly superseded** (see file)
- [Separate share prompt, streaming preview, and confirmation](docs/decisions/2026-11-21-separate-share-prompt-streaming-preview-and-confirmation.md) — 2026-11-21

## Podcasts and downloads

- [Podcast playback: engine, chapters, and position (approved plan)](docs/decisions/2026-11-21-podcast-playback-engine-chapters-and-position-approved-plan.md) — 2026-11-21 — **partly superseded** (see file)
- [Chapter extraction: fetch path, refresh, and JSON parser](docs/decisions/2026-11-21-chapter-extraction-fetch-path-refresh-and-json-parser.md) — 2026-11-21
- [Podcast step 3: audio URL storage and Media3 engine](docs/decisions/2026-11-21-podcast-step-3-audio-url-storage-and-media3-engine.md) — 2026-11-21
- [Podcast step 4: player UI choices](docs/decisions/2026-11-21-podcast-step-4-player-ui-choices.md) — 2026-11-21
- [Player enhancements after device testing](docs/decisions/2026-11-21-player-enhancements-after-device-testing.md) — 2026-11-21
- [Player affordances after the second device review](docs/decisions/2026-11-21-player-affordances-after-the-second-device-review.md) — 2026-11-21
- [Background downloads (podcast episodes and AI model)](docs/decisions/2026-11-24-background-downloads-podcast-episodes-and-ai-model.md) — 2026-11-24

## Tags and filtering

- [Filter articles by feed](docs/decisions/2026-11-22-filter-articles-by-feed.md) — 2026-11-22 — **partly superseded** (see file)
- [Feed filter drawer replaces the dropdown](docs/decisions/2026-11-22-feed-filter-drawer-replaces-the-dropdown.md) — 2026-11-22
- [Tags: model, storage, colour, and article filter](docs/decisions/2026-11-22-tags-model-storage-colour-and-article-filter.md) — 2026-11-22 — **partly superseded** (see file)
- [Unread chip in the tag filter](docs/decisions/2026-11-22-unread-chip-in-the-tag-filter.md) — 2026-11-22
- [Tag management pages](docs/decisions/2026-11-22-tag-management-pages.md) — 2026-11-22
- [Tag edit: keep the assigned colour, no picker](docs/decisions/2026-11-22-tag-edit-keep-the-assigned-colour-no-picker.md) — 2026-11-22

## OPML import and export

- [OPML import/export and supporting refactors](docs/decisions/2026-11-23-opml-import-export-and-supporting-refactors.md) — 2026-11-23 — **partly superseded** (see file)
- [OPML import preview](docs/decisions/2026-11-24-opml-import-preview.md) — 2026-11-24
- [Tags in OPML import and export](docs/decisions/2026-11-25-tags-in-opml-import-and-export.md) — 2026-11-25

## Daily recommendation

- [D1 — LiteRT-LM 0.20.0 embedding runtime](docs/decisions/2026-11-29-daily-recommendation-embedding-runtime.md) — 2026-11-29
- [D2 — EmbeddingGemma 2 Text 270M model and delivery](docs/decisions/2026-11-29-daily-recommendation-embedding-model-and-delivery.md) — 2026-11-29
- [D3 — Daily recommendation enablement](docs/decisions/2026-11-29-daily-recommendation-enablement.md) — 2026-11-29
- [D4 — Daily-recommendation history in Room](docs/decisions/2026-11-29-daily-recommendation-history.md) — 2026-11-29
- [D5 — Best-effort refresh before ranking](docs/decisions/2026-11-29-daily-recommendation-refresh.md) — 2026-11-29
- [D6 — Failed recommendation explanation](docs/decisions/2026-11-29-daily-recommendation-explanation-failure.md) — 2026-11-29
- [D7 — Article embedding cache in Room](docs/decisions/2026-11-29-daily-recommendation-embedding-cache.md) — 2026-11-29
- [D8 — Interaction signals for the interest profile](docs/decisions/2026-11-29-daily-recommendation-interaction-signals.md) — 2026-11-29
- [D9 — Isolated 08:30 work chain](docs/decisions/2026-11-29-daily-recommendation-scheduler.md) — 2026-11-29 — **partly superseded** (per-slot work; see D14)
- [D10 — Summary-model availability](docs/decisions/2026-11-29-daily-recommendation-llm-availability.md) — 2026-11-29
- [D11 — Daily retry window and pending recovery](docs/decisions/2026-11-29-daily-recommendation-retry-window.md) — 2026-11-29 — **partly superseded** (slot window and grid retries; see D14)
- [D12 — Podcast progress from stored positions](docs/decisions/2026-11-29-daily-recommendation-podcast-position.md) — 2026-11-29
- [Ranking relevance threshold](docs/decisions/2026-11-29-daily-recommendation-ranking-threshold.md) — 2026-11-29
- [D13 — Stale pending recommendation cleanup](docs/decisions/2026-11-30-daily-recommendation-stale-pending-cleanup.md) — 2026-11-30 — **partly superseded** (rolling 2h30 cut-off; see D14)
- [D14 — Multiple daily recommendation schedules](docs/decisions/2026-12-04-daily-recommendation-multiple-schedules.md) — 2026-12-04

## Search

- [Article search: local text plus cached EmbeddingGemma vectors](docs/decisions/2026-11-30-article-search-hybrid-embeddings.md) — 2026-11-30

## Quality and accessibility

- [Storage tests on the JVM with Robolectric](docs/decisions/2026-11-18-storage-tests-on-the-jvm-with-robolectric.md) — 2026-11-18
- [Milestone 8: local data, offline policy, and accessibility verification](docs/decisions/2026-11-19-milestone-8-local-data-offline-policy-and-accessibility-verification.md) — 2026-11-19 — **partly superseded** (see file)

## Release and CI

- [GitHub Releases distribution with per-commit builds](docs/decisions/2026-11-19-github-releases-distribution-with-per-commit-builds.md) — 2026-11-19 — **superseded** (see file)
- [Release keystore is PKCS12; CI derives the key password from the store password](docs/decisions/2026-11-20-release-keystore-is-pkcs12-ci-derives-the-key-password-from-the-store-password.md) — 2026-11-20
- [Keep Kotlin multifile part classes in the release build](docs/decisions/2026-11-20-keep-kotlin-multifile-part-classes-in-the-release-build.md) — 2026-11-20
- [One rolling `latest` release replaces per-commit releases](docs/decisions/2026-11-20-one-rolling-latest-release-replaces-per-commit-releases.md) — 2026-11-20 — **superseded** (see file)
- [Separate Test and Release workflows](docs/decisions/2026-11-20-separate-test-and-release-workflows.md) — 2026-11-20 — **partly superseded** (see file)
- [Releases are built from version tags](docs/decisions/2026-11-30-tag-triggered-releases.md) — 2026-11-30
