# 2026-11-23 — Article identity: guid first, link fallback, linkless entries stored

**Status:** Active

**Decision:** An entry is identified within its feed by its trimmed `guid`, or
by its trimmed `link` when the guid is absent. Entries with neither are skipped.
`articles.link` is now nullable (schema v7, hand-written `MIGRATION_6_7`, which
rebuilds the table and preserves all existing data and child rows). The two
unique indexes `(feedId, guid)` and `(feedId, link)` remain the storage
authority; chapters and metadata refresh use the same `guid ?: link` key. A
linkless article is readable, playable and summarizable, but "Abrir original"
and both share actions are hidden because there is no URL to open or share.

This supersedes the parts of the 2026-11-18 article-identity decision and the
2026-11-19 feed-item-mapping decision that said linkless entries are not stored
and that link is required.

**Alternatives considered:**

1. Keep `link` required and skip guid-only entries (the old behavior) —
   rejected: real feeds omit item links and then appear empty.
2. Add a derived `identityKey` column or a title slug — rejected by the user:
   the two existing unique indexes already express `feedId + guid` with link as
   fallback, and no extra derived data is needed.
3. Keep `link NOT NULL` with an empty-string sentinel — rejected: less honest
   than a nullable column and would need extra checks in every consumer.

**Rationale:** The fix stays small and readable: one shared identity helper, a
nullable column, and a table rebuild. No new column, no synthetic keys, no
change to the UI's existing "only open/share valid http(s) URLs" rule.

**Consequences:** Two entries with different guids but the same link still
merge into one row, because the link index remains a safety net. An article
that was first stored without a link keeps a null link forever; if a later
refresh supplies one, metadata is refreshed but the link column is not
overwritten. Entries with neither guid nor link are skipped so no invented
identity can create false duplicates. Verified with 490 passing JVM tests and a
successful debug APK assemble; manual verification of a linkless feed on a
device is still pending.
