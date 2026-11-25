# 2026-11-19 — Strict add-feed validation before saving

**Status:** Active

**Decision:** Adding a feed validates the name and URL locally, rejects
a URL already stored, then fetches and parses the feed. Nothing is
persisted unless the fetch succeeds. A reachable feed that parses with
zero items is accepted (a new blog legitimately has no posts). The name
is required, trimmed, and capped at 80 characters; the URL must be an
absolute `http`/`https` URL with a host.

**Alternatives considered:**

1. Save first and validate in the background — keeps the tap instant,
   but leaves a broken feed imitating a working one until refresh.
2. Save on URL validity only and surface fetch errors in the list — the
   same problem, plus it lets a typo stay forever.
3. Save on failure with a "retry" flag — more state for no MVP benefit.

**Rationale:** A list of feeds that silently fail to download is worse
than a clear "I could not fetch this" at add time, and the user is
already looking at the form when the error occurs.

**Consequences:** Feeds cannot be added offline. Editing an existing feed
does not re-fetch unless its URL changed, so renaming works offline. A
duplicate URL is rejected by a repository check before fetching, and
still caught by the unique index if two writes race
(`DuplicateFeedUrlException`).

**Scope:** Milestone 3 validates reachability only; articles are stored
in Milestone 4. Fetching runs in `Dispatchers.IO` and every failure has
a pt-BR message.
