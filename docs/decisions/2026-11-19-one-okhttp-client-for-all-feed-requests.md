# 2026-11-19 — One OkHttp client for all feed requests

**Status:** Active

**Decision:** A single `OkHttpClient` (`FeedHttp.newClient()`) is created
by `AppContainer` and shared by rssparser. It sets a descriptive
`User-Agent`, a 10 s connect timeout, a 15 s read timeout, and a 20 s
whole-call timeout.

**Alternatives considered:** Default OkHttp timeouts (5 calls × 10 s can
leave the form spinning for minutes), per-request clients (reopens
connection pools), `HttpURLConnection` (no timeouts sharing, no
interceptors), Ktor (a second HTTP abstraction).

**Rationale:** One pool, one set of timeouts, and one place to add
headers. rssparser's own downloader does not set a `User-Agent`; the
interceptor covers both the parser and any future request.

**Consequences:** Raising the timeout is a single constant change. All
failures are mapped to `FeedFetchResult` — `HttpError(code)`,
`NotAFeed`, `Timeout`, `Network`, `InvalidUrl`, `Unknown` — and
cancellation is rethrown so a closed screen cancels its request.

**Correction (2026-11-19 review):** rssparser runs its download and parse in
internal `SupervisorJob` coroutines that do not inherit the caller's `Job`.
Cancellation is still rethrown, but it is observed only after the parser
finishes, so closing a screen does not actually abort the request. Recorded in
`LIMITATIONS.md`.
