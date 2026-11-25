# 2026-11-19 — RSS/Atom parsing with rssparser 6.1.2

**Status:** Active

**Decision:** Feed XML is parsed with
`com.prof18.rssparser:rssparser` 6.1.2, used through `FeedFetcher`. The
project's own code never touches the XML parser. rssparser also supplies
the HTTP call it makes, so it is given the app's shared OkHttp client
(`RssParserBuilder(callFactory = httpClient)`).

**Alternatives considered:**

1. Android's `XmlPullParser` with hand-written RSS and Atom mapping — no
   dependency, but feeds in the wild vary (RSS 1.0/2.0, Atom, RDF,
   namespaced Media/ITunes/YouTube elements, CDATA, entity quirks), and
   mapping them correctly is a large, permanently maintained surface.
2. `rome`/`ROME` (Java) — mature but JVM-oriented, dated API, large
   dependency, and weaker Kotlin interop.
3. `kxml2` — a parser only; the mapping would still be ours.
4. rssparser (chosen) — Apache-2.0, Android-tested, covers RSS and Atom
   with typed models.

**Version pin:** 6.2.0 is compiled with Kotlin 2.4 metadata, which the
Kotlin 2.2 compiler bundled with AGP 9.5.1 cannot read (it reads up to
2.3). 6.1.2 is the newest release that compiles cleanly here; it targets
the OkHttp 4.12 API, whose `okhttp3.Call.Factory` supertype is still
present in OkHttp 5.5.1, so no older HTTP stack is pulled in.

**Consequences:** Parsing errors are the dependency's own exception types
(`RssParsingException`, `IllegalArgumentException`), mapped to
`FeedFetchResult` so UI code never sees them. `rssparser` uses
`XmlPullParserFactory`, which on the JVM resolves to the Android
implementation only under Robolectric, so parser tests run with
Robolectric. A feed the parser rejects is reported as "not a feed"
without being stored.
