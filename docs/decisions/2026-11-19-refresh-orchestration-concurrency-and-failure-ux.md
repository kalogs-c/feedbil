# 2026-11-19 — Refresh orchestration, concurrency, and failure UX

**Status:** Active

**Decision:** `FeedRefreshService` fetches at most four feeds concurrently,
serializes triggers with a process-level mutex, and returns a `RefreshSummary`
with typed per-feed failures. Storage failures are isolated per feed; existing
OkHttp timeouts (10 s connect, 15 s read, 20 s call) are reused and there is no
automatic retry or conditional GET/ETag. Stored articles stay visible while a
refresh runs and after it fails; failures appear in a dismissible banner with
a details dialog and a retry action.

**Alternatives considered:** Sequential refresh (slower with many feeds),
unbounded parallel requests (server and battery unfriendly), automatic retry
with backoff (long waits and repeated load), hiding the list behind a full
spinner (hides already available content), and putting orchestration in the
ViewModel (harder to reuse from a future background worker).

**Rationale:** Each feed is independent, and the UI needs clear partial-failure
feedback without losing reading material. The service depends only on
repositories and a fetch function, so tests use fakes and no live feeds.

**Consequences:** A dead feed is retried only when the user refreshes or on the
next app process launch. Refresh always downloads the full feed; bandwidth is
acceptable at MVP scale. A concurrent manual tap during a refresh is ignored
by the ViewModel and serialized by the service.
