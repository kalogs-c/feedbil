# 2026-11-25 — Tags in OPML import and export

**Status:** Active

**Decision:** OPML export now writes each feed's tags in the standard OPML 2.0
`category` attribute as a comma-separated list on that feed's outline. Feedbil
names containing `,`, `/` or `%` are percent-escaped before XML escaping, so
they survive a round trip; malformed escapes in a foreign file stay literal.
Import decodes the attribute, validates names with `TagInputValidator`, drops
invalid and case-insensitive duplicates, reuses local tags by name through
`TagRepository.create`, and attaches them only to feeds it newly stores. The
preview lists the tags per row and the snackbar counts skipped tag values.
Duplicate rows never modify an existing feed, and slash-delimited categories
from other readers are kept as literal flat tag names.

**Alternatives considered:**

1. Standard `category` attribute with percent-escaping (chosen) - interoperable
   with readers that understand OPML categories, no schema or dependency change
   and a lossless round trip for arbitrary Feedbil tag names.
2. A custom Feedbil namespace carrying exact names, colours and unassigned tags
   - a full backup, but other readers ignore it and two representations would
   have to be kept in sync. Rejected for this task.
3. A separate JSON backup file - exact state but no longer OPML and not portable
   to another reader. Rejected as a different feature.

**Rationale:** Tags are global labels attached to feeds, and OPML already defines
a per-outline `category` list whose slash-free strings represent tags. Reusing
it keeps the existing flat subscription list and SAF flow intact. Colours are
assigned by `TagRepository`, are not user-editable, and must not leak into a
portable format; tags with no attached feed have no outline to travel with.

**Consequences:** Export is not a full backup: colours, unassigned tags,
articles, read state and history are still local only. Imported tags get fresh
palette colours, and tags on rows whose URL is already stored are ignored. A
tag name with `/` is written escaped and reads back exactly inside Feedbil, but
other readers will see the escaped form rather than a hierarchy. XML attribute
whitespace is escaped too, since a parser would otherwise turn tabs and newlines
into spaces. All 602 JVM tests pass and both debug and release APKs assemble;
the SAF pickers, dialog layout and TalkBack still need a device check.
