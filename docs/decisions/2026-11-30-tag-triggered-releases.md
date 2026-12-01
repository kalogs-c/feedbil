# 2026-11-30 — Releases are built from version tags

**Status:** Active

**Decision:** `.github/workflows/release.yml` builds and publishes the signed
APK only when a `vMAJOR.MINOR.PATCH` tag is pushed, or when the workflow is
manually dispatched on such a tag. Pushes to `main` no longer publish
anything. Each tag gets its own GitHub Release and APK asset; there is no
shared `latest` tag.

The tag is the only version source:

- `versionName` is the tag without its `v` (`v1.2.3` → `1.2.3`).
- `versionCode` is `major * 10000 + minor * 100 + patch` (`1.2.3` → `10203`).
- Tags that do not match the pattern (`v1.2`, `v1.2.3-rc1`) fail the run
  before any build starts, as do tags whose minor or patch is 100 or more
  (they would collide with the next major) and `v0.0.0` (`versionCode` 0 is
  not valid for Android).

`make_latest: true` keeps `/releases/latest` resolving to the newest
release, so the README download link keeps working. `overwrite_files` lets a
failed tag build be re-dispatched without deleting the release first. The
Test workflow is unchanged and still runs on the tag push, but the release
job does not wait for it.

This supersedes the rolling `latest` release decision (2026-11-20) and the
`main`-push trigger in the separate-workflows decision (2026-11-20). The
Test/Release separation itself stands.

**Alternatives considered:**

1. Keep publishing a rolling snapshot on every `main` push in addition to
   tagged releases — rejected: the user wants a published build to mean a
   deliberate version, and dev builds are installed locally already.
2. Keep `versionCode` as `git rev-list --count HEAD` — ties the update
   ordering to commit history, which can repeat or decrease after a rebase or
   force-push. Deriving it from the tag keeps ordering tied to the release.
3. Run the unit tests inside the release job before signing — rejected by the
   user again; the Test workflow still runs on the tag push.
4. Support pre-release suffixes (`v1.2.3-rc1`) with `prerelease: true` — not
   needed yet; revisit if a release candidate is ever wanted.
5. Tag the commit in CI after a successful `main` build — rejected: it
   publishes whatever `main` happens to be instead of what the user chose.

**Rationale:** A tag states intent and a version. It decouples "what is
released" from "what landed on `main`", lets older builds stay downloadable,
and removes the history-dependent version code. The first tagged release
(`versionCode` 10000+) upgrades cleanly over the previous count-based
builds.

**Consequences:** A fix reaches published users only when a new tag is
pushed. Tags must never be moved to a different commit: the `versionCode`
would repeat and Android would not offer the update. `versionCode` grows by
release, not per commit, so there is ample room (up to `major` 214, with
minor and patch below 100). The old `latest` release and tag must be deleted
once by hand so `/releases/latest` points at the newest tagged release; after
that, CI never deletes releases. Restricting who may push `v*` tags is a
GitHub ruleset setting, outside the repository files.
