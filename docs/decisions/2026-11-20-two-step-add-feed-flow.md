# 2026-11-20 — Two-step add-feed flow

**Status:** Active

**Decision:** Adding a feed is now a two-page flow inside the existing
`feedForm` destination: a URL page with the prompt "Qual a url do feed?", a
bottom arrow (Enter also advances), then a name page titled "Adicionar feed"
with the name prefilled from the feed's RSS `<title>`. Verification failures
stay on the URL page and their reason appears directly under the URL input.
Back on the name page returns to the URL page; back on the URL page exits the
flow. Editing a feed keeps the original single screen with both fields. A
successful verification is cached in the ViewModel so saving never fetches a
second time.

**Alternatives considered:**

1. Apply the wizard to editing as well — one consistent form, but renaming
   would require a fetch and would reverse the approved offline-rename rule.
2. Derive the suggested name from the URL host — no data-layer change, but the
   name would be invented instead of supplied by the feed.
3. Separate navigation destinations per step — system back works natively,
   but the parsed items and suggested name cannot travel as route arguments
   without either a shared ViewModel or a second fetch.
4. Let the name-page back arrow exit the flow — fewer states, but loses a
   verified URL the user may want to tweak.

**Rationale:** The request targets the add flow specifically. Keeping the
ViewModel alive across both pages preserves the verification result for the
initial-articles write (M4 decision) with no new dependencies or routes. The
channel title is feed-provided data, so using it as an editable suggestion does
not invent article content; a blank or missing title leaves the field empty
and the existing name validation applies. A shared ViewModel step is the
smallest change that satisfies the requested layout and back behavior.

**Consequences:** `FeedFetchResult.Success` carries an optional title; the
name field is prefilled from that title (trimmed and capped at 80 characters)
but stays editable, and a new URL replaces the suggestion.
`FeedFormViewModel` owns `FeedFormStep` and a `BackHandler` mirrors its
internal back behavior for system back. The URL is verified on "next" rather
than on save, so adding remains impossible offline; edit-mode behavior is
unchanged. New pt-BR strings cover the prompt, arrow label, and saving state.
