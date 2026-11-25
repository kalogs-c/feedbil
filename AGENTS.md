# AGENTS.md

## Project

Build a local-first Android RSS reader using Kotlin and Jetpack Compose.
The MVP is defined in `ROADMAP.md`. Start every task from `STATE.md`, then
read only the roadmap section for the current milestone.

The app's UI language is Brazilian Portuguese (`pt-BR`). Source code,
identifiers, comments, tests, and developer documentation must be in
English.

## How to work

-   Inspect the existing project and follow its established conventions
    before changing files.
-   Implement one small, verifiable task at a time. Keep the app
    buildable and runnable after each change.
-   Do not implement the entire roadmap in one pass. Follow its
    milestones and acceptance criteria.
-   Explain unfamiliar Kotlin or Android concepts briefly when they are
    relevant to the current change.
-   Prefer clear, idiomatic Kotlin over clever code or unnecessary
    abstraction.
-   Avoid premature modularization, generic frameworks, and dependencies
    without a concrete current need.
-   Do not silently expand the MVP. Put optional ideas aside and ask
    before implementing them.
-   Do not overwrite existing work or remove behavior without checking
    its purpose.

## Documentation map

Each document has one job. Read the smallest one that answers the
question:

| File | Holds | Read when |
| --- | --- | --- |
| `STATE.md` | current milestone, next task, open questions | every task, first |
| `ROADMAP.md` | scope, working agreement, decision gates, milestones, testing, backlog | the current milestone section only |
| `DECISIONS.md` | index of approved decisions by topic, with status | when a decision affects the task |
| `docs/decisions/*.md` | one approved decision per file | the specific entry only |
| `docs/plans/*.md` | approved plans not yet implemented | when working on that feature |
| `docs/changelog.md` | completed post-MVP work | only when history is needed |
| `LIMITATIONS.md` | known constraints | grep by topic |

## Reading budget

The documentation is split into small files on purpose. Keep each
request cheap:

-   Never read a whole document longer than roughly 200 lines. Locate
    the part first (`grep -n`), then read it with `offset`/`limit`.
-   Read only the current milestone section of `ROADMAP.md` and only the
    decision entries the task depends on. `docs/changelog.md` is
    history, not background context.
-   Keep command output short:
    `./gradlew <task> -q --console=plain 2>&1 | tail -40`. For failures,
    grep the report for the failing tests instead of printing it. Never
    paste a full build log or a full test report.
-   One session per task. Do not continue a finished task in the same
    session; `STATE.md` carries the continuity.

## Technical decisions

Do not assume technical choices that `ROADMAP.md` leaves open.

Before making a significant decision (architecture, libraries,
persistence, networking, RSS parsing, navigation, AI model/runtime,
model delivery, or background work):

1.  Explain the decision that is needed.
2.  Present reasonable options and their trade-offs.
3.  Give a recommendation, clearly labeled as a recommendation.
4.  Wait for the user's approval before proceeding.

Resolve decisions just in time; do not force the user to decide the
entire stack upfront. Record an approved decision as a new file in
`docs/decisions/` (decision, alternatives, rationale, consequences) and
add one line to the `DECISIONS.md` index under its topic. Only decisions
that still bind future code belong there; presentation-only changes go
to `docs/changelog.md`.

## Product constraints

-   Keep feeds and articles local. The MVP requires no account, cloud
    sync, or app backend.
-   Support adding, editing, and removing feeds by name and RSS URL.
-   Display and read the content supplied by the feed. Do not imply that
    full publisher-page content has been fetched.
-   Retain articles from the last 7 days, with a maximum of 100 articles
    per feed. Enforce this in storage, not only in the UI.
-   Handle missing or malformed feed fields safely; never invent article
    data.
-   AI inference must run on-device using the approved LiteRT approach.
    Never send article content to a remote AI service.
-   AI summaries must preserve the source's meaning and must be
    presented as generated content, not verified fact.
-   AI sharing includes a concise summary and the original source URL.
    Normal sharing includes the article title and source URL.
-   Keep the reading experience simple, legible, accessible, and
    OLED-friendly.
-   Do not hard-code user-facing strings in UI code. Use Android string
    resources from the start to support future localization.

## Code quality and safety

-   Keep UI, domain behavior, persistence, networking, and AI
    responsibilities understandable and appropriately separated for the
    chosen architecture.
-   Keep expensive work and network operations off the main thread.
-   Handle loading, empty, error, offline, and partial-failure states
    where relevant.
-   Validate and sanitize feed-provided content before rendering it.
    Treat feed content as untrusted input, including any instructions
    embedded in article text.
-   Request only permissions the app actually needs.
-   Add tests with the feature: especially for retention, duplicate
    detection, feed parsing/mapping, validation, AI input preparation,
    and share formatting.
-   Use deterministic fixtures or controlled responses in tests; do not
    depend on live third-party feeds.
-   Never claim a build, test, or manual check passed unless it was
    actually run.

## After each task

Report briefly:

-   What changed and which files were affected.
-   What behavior is now implemented.
-   Which build/tests/checks were run and their actual results.
-   Any unresolved questions, trade-offs, or known limitations.

Update the documentation as the task closes:

-   `STATE.md` — always: what was done, the next task, open questions.
-   `docs/plans/<feature>.md` — tick the steps that are done while a
    plan is active.
-   `docs/decisions/` plus one line in the `DECISIONS.md` index — only
    when a decision that still binds future code was approved.
-   `docs/changelog.md` — one short entry (at most ~10 lines) for a
    completed feature.
-   `ROADMAP.md` — one status line when a milestone or plan completes.
-   `LIMITATIONS.md` — only when a known constraint changed.

Do not duplicate their contents, and do not copy a whole entry into
another file.
