# 2026-11-19 — Links open in the external browser

**Status:** Active

**Decision:** Both the inline links in article content and the "Abrir
original" action use Compose's `LocalUriHandler` (the platform `ACTION_VIEW`
intent). `HttpUrlValidator` allows only absolute `http`/`https` URLs with a
host before any URL is opened or rendered as an image.

**Alternatives considered:** Custom Tabs (`androidx.browser`) keeps the user
closer to the app but adds a dependency; an in-app `WebView` is the heaviest
option and blurs the distinction between RSS content and a fetched publisher
page.

**Rationale:** External browser is predictable, needs no new dependency, and
matches the user's choice.

**Consequences:** Following a link leaves the app. Unsafe schemes become
plain, non-clickable text, so embedded instructions in feed content cannot
trigger navigation. A missing browser is swallowed rather than crashing the
screen: a guarded `UriHandler` is provided around the detail content, so
inline links and the "Abrir original" button share the same behavior.
