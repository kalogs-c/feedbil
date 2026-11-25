# 2026-11-21 — Chapter extraction: fetch path, refresh, and JSON parser

**Status:** Active

Three follow-up choices for podcast Step 2 (chapter extraction), approved by the
user after the storage milestone:

1. **One fetch per feed.** `FeedFetcher` downloads the feed XML once with the
   shared OkHttp client, passes the string to rssparser's `parse(String)` for the
   typed items, and extracts psc chapters and the `podcast:chapters` URL from the
   same bytes. This changes the injected function from `getRssChannel(url)` to
   raw-XML download, so HTTP status/timeout/network failures must be mapped to
   the existing typed `FeedFetchResult` values in our own code. Rejected: a
   second GET for chapters (doubles requests) and an OkHttp interceptor
   side-channel (hidden coupling, hard to test).
2. **Chapters are refreshed on every feed refresh, including for articles
   already stored.** This deliberately does not follow the "stored article
   content is immutable" rule: chapters are feed-provided navigation metadata,
   and some publishers add or correct them after publishing an episode. The
   chosen precedence (psc → description timestamps → Podcast Index JSON) is
   re-evaluated per refresh and the article's chapter rows are replaced.
   Rejected: writing chapters only for newly inserted articles, which would
   never pick up later chapter data.
3. **Podcast Index JSON is parsed with `org.json`** from the Android platform,
   with no new dependency. It is available under Robolectric for JVM tests.
   Rejected: adding `kotlinx-serialization-json` and pinning another version to
   the Kotlin 2.2 toolchain for a small, flat JSON shape.

**Consequences:** `FeedFetchResult.Success` carries chapter drafts along with
the parsed items (drafts have no local article id until insert). HTTP error
mapping moves out of rssparser for the feed request, so its existing typed
result categories must be preserved by tests. Chapter titles and JSON fields
remain untrusted input: titles are bounded and sanitized, the JSON endpoint is
fetched with the shared client's timeouts, and list sizes are capped.
