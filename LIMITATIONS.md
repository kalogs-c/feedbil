# Limitations

Known MVP limitations and constraints. This file lists current known
issues only; it is not a roadmap. Update it as milestones complete.

- Feed refresh is manual, happens once when the app process starts if
  background sync is off, or runs on an opt-in WorkManager periodic schedule
  (15 minutes to 7 days). Returning to an already-running app still does not
  refresh, and a failed launch refresh is not retried automatically. WorkManager
  intervals are inexact and Doze can delay them.
- Feeds are downloaded in full on every refresh; no conditional GET/ETag or
  caching is implemented, so a manual refresh always uses the network.
- Per-feed refresh failures are kept in memory for the current session. After
  a restart, only an old `lastFetchedAt` hints that a feed has been failing.
- If count retention trims an article row that the RSS feed still serves, the
  next refresh can reinsert it as a fresh row with a new id. That loses read
  state, podcast progress, cached summary, chapters, embeddings and
  recommendation history. Date-only count trim removed the unread-first cycle,
  but this resurrection case still needs a follow-up fix.
- Cancelling a fetch (for example by leaving the add-feed screen) does not
  abort the in-flight HTTP request. rssparser runs its download and parse in
  internal coroutines with their own `Job`, so cancellation is observed only
  after parsing finishes. The result is discarded, but the request keeps using
  network resources until it completes.
- Entries with neither a guid nor a link are not stored, because there is no
  stable key for them. Entries with a guid but no link are stored and readable,
  but cannot be opened in a browser or shared. Titles are never invented: a
  missing title is shown as "Sem título".
- Article images are loaded on demand from URLs supplied by the feed. Text
  remains readable offline, but images (including the hero image below the
  article metadata) do not appear without a network connection and are not
  cached on disk by the app beyond Coil's in-memory and HTTP caches. Loading
  an image contacts the host named by the feed, which may be a third-party
  tracker.
- The hero image uses only per-item image fields (`itunes:image` on the item,
  `media:thumbnail`, `media:content`, image enclosures and the first image
  found in the description/content). Channel-level art — for example a
  podcast's show `itunes:image` — is deliberately not used, so an episode with
  no image of its own shows no hero. rssparser treats any `media:content` URL
  as an image, so a non-image URL can end up as the hero (it simply fails to
  decode), and the first image in a description can be a tracking pixel.
  The hero fills the text column at its natural aspect ratio with no crop or
  height cap, so tall or square art can push the article text down.
- Only the first inline image block matching the hero URL is suppressed to
  avoid showing the same picture twice; later repeats are kept.
- Relative inline image URLs are resolved against the article's link. When the
  feed supplies no valid article link, those images are omitted. Relative links
  in article text remain unsupported: only absolute HTTP(S) `href` values open.
- Images embedded inside a sentence are rendered as their own block between
  paragraphs instead of flowing inline with the text.
- HTML tables render as aligned rows and columns, but `colspan` and `rowspan`
  are ignored: a cell that uses them occupies a single column, so the layout
  may not match the publisher's original table. Its text is still shown.
- A table nested inside a table cell is flattened into that cell's text instead
  of being rendered as a separate table.
- Images inside a table are dropped rather than rendered as images; the rest of
  the table and article still render. This keeps the table layout intact.
- Tables are capped at 50 rows and 20 columns per row. Extra rows and cells are
  parsed but discarded, so a pathological feed cannot stall layout; the cap is
  deliberately below the 200,000-character HTML limit.
- Tables wider than the screen scroll horizontally instead of shrinking text.
  Column widths fill the available space up to a capped maximum, then use a
  minimum width that triggers the horizontal scroll.
- Table layout and TalkBack cell descriptions are covered by JVM Compose tests,
  but visual rendering and real TalkBack traversal still need a manual device
  check by the user.
- If feed markup contains a skipped tag such as `<script>` or `<iframe>` with
  no closing tag, parsing continues after its opening tag, so that tag's body
  may be shown as plain text. It is never executed, but it can be noisy.
- An HTML comment with no closing `-->` is left in the source and treated as
  ordinary markup, so its body may be shown as plain text. A complete comment is
  always removed before rendering or summarization, so it cannot inject markup
  or hidden instructions.
- The article detail screen has no instrumented UI tests; loading, read-state
  and formatting behavior is covered at the ViewModel and formatter level.
- Adding a feed requires a network fetch that proves the URL is a
  reachable feed, so feeds cannot be added offline. Renaming an existing
  feed works offline; changing its URL does not.
- `http://` feeds are allowed, so feed requests can travel unencrypted
  (decided on purpose; see `DECISIONS.md`).
- The feed and article-list screens have no instrumented UI tests: behavior is
  covered by ViewModel tests and Robolectric Compose tests that assert
  accessible names and rendered states. The agent had no device available, so
  manual device checks were run by the user instead (all passed, 2026-11-19).
- The project builds with the Windows-installed Android SDK from the
  Windows side. Linux/WSL builds are not supported: the project resides
  on the Windows filesystem and the Windows SDK build-tools are not
  Linux-compatible.
- Articles published without a usable date are stored with the time the
  app saw them, and the app displays that value as their date. The
  stored value cannot be distinguished from a real publication date
  later (decided on purpose; see `DECISIONS.md`).
- Duplicate detection compares the trimmed `guid` first and falls back to the
  trimmed `link`, scoped to a feed. The same article re-published under a URL
  with different query parameters is stored twice when it has no guid, and two
  entries that share one link but have different guids are still merged into a
  single article.
- Retention runs after a feed update and once when the app starts.
  Nothing prunes while the app is closed, so expired articles can remain
  on disk until the next launch or refresh. Settings changes also take effect
  at the next refresh or startup. Both limits can be set to "Desativado", in
  which case nothing is pruned and articles accumulate until a feed or article
  is removed explicitly.
- The on-device summary model is a ~2.59 GB one-time download and uses roughly
  1.7 GB peak RAM on CPU. A supported 64-bit Android device with enough free
  storage and memory is required; smaller/older devices may fail to load it.
  The APK does not include the model.
- In the shipped app, Gemma 4 E2B is the only model on the model-configuration
  page; other models must be imported as a local `.litertlm` file. Validation
  checks the extension, a non-empty file and the recorded byte count, not model
  compatibility. An incompatible file fails with a typed error when LiteRT
  first loads it. The embedding model now has its own spec, private file and
  transfer id, but its enablement UI is not shipped yet (D3). The daily cache
  stores at most 10 vectors per run, so a large backlog is filled over several
  days; vectors from another model or dimension are deleted at the start of a
  run.
- The whole feed-provided article text is used without a dedicated AI input
  limit. The M5 HTML sanitizer still caps input at 200,000 characters, so
  extremely long articles are shortened at that point, and longer articles may
  exceed the model's effective context window. The app reports a specific error
  instead of a summary; both limits can be tuned after real-device use.
- Generated summaries are cached in the local database on the article row and
  survive screen closes and app restarts. They are not versioned or validated
  for freshness: article content is immutable in storage, but a summary made
  by an older model would not be regenerated automatically. Switching the
  active model clears every cached summary through a DAO update, so old output
  is never presented as output of the new model; summaries are then generated
  again only when the user asks. Cached
  text is hidden until the user taps the sparkles icon. AI sharing does not
  reuse it: a separate short summary is generated with the sharing prompt. A
  failed cache write is silent: the generated
  text is still shown for the current screen, but the next open falls back to
  generation.
- Shared AI text contains only the summary and the source URL, with no
  "generated by AI" marker; recipients cannot tell it from source material.
  The article screen still labels generated summaries (an approved override;
  see `DECISIONS.md`).
- Share actions are hidden when the article's feed link is not a valid
  `http(s)` URL, because only such URLs are opened or shared.
- AI sharing generates a second, shorter summary with its own prompt (one or
  two sentences, preferably 20–35 words, 40 output tokens). The 40-token cap
  may cut off longer pt-BR output. It is kept only in the article
  screen's memory: the first AI share on a freshly opened article needs the model
  and a new inference even when the reading summary is cached in the database,
  and leaving the screen discards it.
- The AI-share preview is read-only and its share button is disabled while the
  short summary streams, so only final text can be sent. Cancel aborts generation
  and a failure closes the preview in favor of the fallback dialog. If the app is
  backgrounded before confirmation, no preview or chooser is restored.
- If the app is backgrounded while AI-share inference is running, the share
  is not opened when inference finishes. Collection is limited to RESUMED
  to avoid starting an activity from the background, and share events are
  not replayed to a later collector.
- The model is downloaded from Hugging Face, which requires network access the
  first time. Inference itself is offline; the feed text is never uploaded.
  The expected byte count is pinned in `ModelSpec`; if the publisher
  replaces the model file, that constant must be updated or downloads will be
  rejected as the wrong size. Integrity checking is size-only, not a checksum:
  a corrupted file of exactly the pinned size would pass.
- The LiteRT-LM AAR ships 64-bit native libraries only (`arm64-v8a`, `x86_64`).
  On a 32-bit device the model can still download, but summary generation fails
  with a typed error instead of crashing the app.
- App data is never backed up (`allowBackup="false"`). Uninstalling the app or
  clearing its data permanently removes all feeds and articles; there is no
  in-app account or server-side restore (decided on purpose; see
  `DECISIONS.md`).
- There is no proactive offline indicator. With no connection, stored articles
  remain readable and the AI summary works once the model is present, but
  images do not load and any refresh or feed addition fails with a localized
  network/timeout error. No `ACCESS_NETWORK_STATE` permission is requested
  (decided on purpose; see `DECISIONS.md`).
- Compose UI tests run on the JVM with Robolectric and assert accessible names
  and states; they are not a substitute for on-device TalkBack traversal. The
  corresponding manual checks (dark theme, font scaling, TalkBack focus and
  announcements, airplane mode, network interruption, real feeds, share
  targets, and AI responsiveness) were run by the user on a physical device
  and all passed (2026-11-19).
- GitHub Releases are built from `vMAJOR.MINOR.PATCH` tags, not from every
  `main` push, so a fix reaches a published APK only when a new tag is
  pushed. Each release keeps its APK, but a tag must never be moved to a
  different commit: `versionCode` is derived from the tag
  (`major*10000 + minor*100 + patch`), so reusing a tag repeats the version
  code and Android does not offer the update. Pre-release suffixes such as
  `-rc1` are rejected. Builds are signed with a self-signed key held in
  Actions secrets, not reviewed by Google Play. If that key is lost or
  rotated, users must uninstall before installing a build signed with a
  different key.
- Article day-group headers are computed from the current local date when the
  list recomposes. An app left open across local midnight keeps the previous
  "Hoje"/"Ontem"/weekday labels until the list recomposes (for example after a
  refresh or navigation).
- A day section's rows are composed together inside one rounded card, so the
  list is lazy per day rather than per row. The 7-day retention limit keeps the
  number of sections small, but a single very busy day renders all of its rows
  at once. Header text, card content and heading semantics are checked in
  Robolectric Compose tests, but pinning and appearance need a visual device
  check.
- Chapter extraction recognises `<psc:chapters>` only in RSS `<item>` elements
  and only for the exact Podlove Simple Chapters namespace
  (`http://podlove.org/simple-chapters`). Atom `<entry>` chapters and other
  chapter namespaces are ignored.
- Description-derived chapters are a heuristic: a `HH:MM:SS - Title` or
  `MM:SS - Title` line in the feed's description/content is treated as a
  chapter. Prose that happens to match that shape can appear as a chapter.
  Lists are capped at 50 entries and deduplicated by start time.
- A failed Podcast Index chapters request is silent: the article keeps any
  chapters from psc or its description, or shows none, and no error is surfaced
  to the user. Chapter JSON is fetched only when the first two sources are
  empty. A feed whose episodes provide neither psc nor timestamped descriptions
  can trigger one sequential JSON request per retained article on every refresh
  (up to the 100-article cap); these requests use the shared client's timeouts
  but are not parallelised or cached.
- Chapter titles are stripped of markup and decoded for common entities, but
  unusual or unrecognised entities remain as literal text.
- The Media3 playback service, notification controls, audio focus, lock-screen
  behavior, streaming, resume and TalkBack have no automated device tests and
  have not been verified on a physical device yet. The JVM tests cover ViewModel
  actions, formatter annotations and Compose semantics only.
- Inline timestamp links use a gesture detector over the rendered text rather
  than native link annotations, so they respond to taps but are not exposed as
  separate TalkBack links; the chapter sheet rows are the accessible way to
  jump to a section.
- A saved position is written on pause, seek, playback end, screen stop and a
  30-second throttle. If the process is killed abruptly, up to ~30 seconds of
  listening position can be lost.
- Opening a podcast article whose episode is not already loaded prepares its
  audio in the single shared player, which performs a small network read and
  stops any episode that was playing. There is no separate metadata-only
  player, so switching to a different podcast interrupts listening by design;
  reopening the same episode adopts the player's live position. The idle media
  notification stays hidden until play. The guard trusts the in-memory player
  snapshot: if the playback service dies while the app is running, a reopened
  article may not re-prepare its audio.
- A player error (for example a dead enclosure URL) only stops the loading
  indicator; the mini-player offers no retry or error message. Tapping play
  attempts to resume anyway, so reading is never blocked.
- The progress control's appearance (the thin LinearProgressIndicator split,
  with no visible thumb) is visual only and cannot be asserted by JVM Compose
  tests; it needs a device check. The slider's enabled state, accessible
  description and the ViewModel's seek mapping are covered by tests, but
  drag/tap gestures are not.
- `POST_NOTIFICATIONS` is requested contextually for downloads and for the
  opt-in background-sync notification, each with its own one-time rationale.
  Media foreground-service notifications are expected to be exempt from that
  runtime permission, but this assumption still needs a device check. If the
  user denies permission, downloads and sync still run silently.
- Streamed audio uses ExoPlayer's default `HttpURLConnection` data source (with
  the Feedbil User-Agent and feed timeouts), not the shared OkHttp client.
  Streams are not cached by the app, so streaming playback needs a network
  connection; only episodes the user explicitly downloads play offline.
- The article-list feed filter is session-only: it is not saved, so it resets
  when the article-list ViewModel is recreated. Only one criterion can be
  active at a time: tag and feed filters replace each other rather than
  combining. The
  drawer lists every saved feed, including feeds with no retained articles.
  Its unread badges count only retained articles and hide zero counts.
  The 80% width overrides Material 3's default 360 dp sheet cap, so on very
  wide screens the drawer grows with the screen; tablets are out of MVP
  scope. Edge-swipe opening and closing use Material 3's default gesture
  handling;
  their feel and TalkBack behavior still need a device check.
- When a filter matches no articles, both the banner and the empty-state
  button show "Mostrar todos" and do the same thing. The duplicate is
  intentional for now (the banner stays visible in every filtered state);
  TalkBack announces two identically named buttons.
- The article-list tag filter is session-only, like the feed filter: the
  accordion state and selected tags reset when the article-list ViewModel is
  recreated. Several tags combine with AND against each article's feed; a feed
  must carry every selected tag. There is no OR mode and no way to combine a
  tag with a feed filter.
- Creating a tag writes it to the global registry immediately, so abandoning
  the feed form leaves an unused tag that still appears in the picker and on
  the tags page. Tags can now be renamed, deleted and attached to feeds from
  that page.
- New tags get a random colour from the fixed eight-colour palette until it runs
  out, so two tags can share a dot colour. A tag keeps that colour for its whole
  life: the edit page has no colour picker, so getting a different colour means
  deleting and recreating the tag.
- If storing a feed's tag assignments fails during save, the failure is
  silent: the feed is saved without its tags rather than reporting an error.
  The selection can be edited and saved again later.
- Tag picker chips and the article-list accordion are covered by Robolectric
  Compose semantics tests, but chip sizing, wrapping, the filter icon and
  TalkBack behaviour still need a manual device check.
- "Não vistos" means the article has never been opened (`lastReadAt == null`),
  not that its reading was completed. Opening an article while the unread
  filter is active removes it from the visible list immediately.
- The unread chip is session-only, like the feed and tag filters; it is not
  remembered across app restarts.
- Unread is the only criterion that combines with a feed filter. Ordinary tags
  remain mutually exclusive with feeds: selecting one clears the other.
- The tags page and tag edit page are covered by ViewModel and Robolectric
  Compose tests, but popup layout and TalkBack traversal still need a manual
  device check by the user.
- OPML export writes each feed's name, URL and tags, but not tag colours, tags
  with no attached feed, articles, read state, playback positions or summary
  caches. Imported tags take fresh palette colours, so exporting and
  re-importing does not restore the full app state.
- Tag names in the `category` attribute are percent-escaped when they contain
  `,`, `/` or `%`. Readers that do not know this convention show the escaped
  form. Slash-delimited categories from other readers are kept as literal flat
  tag names, not turned into a hierarchy.
- OPML folders are flattened: a nested outline becomes a plain subscription and
  no folder is mapped to a Feedbil tag. A feed's name comes from the outline's
  `title` or `text`; when both are missing, the URL host is used.
- Import does not fetch or verify any feed. Local URL validation accepts only
  absolute `http(s)` URLs; other entries are shown disabled in the preview and
  are never stored. Existing feeds are never renamed or overwritten, and tags
  from a duplicate row are not attached to them.
- Import is reviewed before writing: new rows start selected, and the user can
  exclude them. Rows whose URL is already stored, repeated later in the file, or
  invalid (URL or name) are disabled with a reason. The snackbar reports
  imported, skipped feed and skipped tag counts; it does not break skipped
  entries down by reason.
- Duplicate detection during import compares URLs exactly as stored. A URL that
  differs only by scheme, trailing slash or case is treated as a different feed,
  matching the rest of the app's duplicate rule.
- An imported document is capped at 2 MB, `DOCTYPE` declarations are rejected,
  and a malformed document makes no changes at all: it fails before the preview
  opens. A valid document with no feeds reports "Nenhum feed encontrado no
  arquivo." instead of opening an empty dialog. Valid entries in a partly
  broken document can still be imported.
- The preview selection is session-only; leaving the Feeds page or cancelling
  discards it. The dialog and its disabled rows have Robolectric semantics tests,
  but their layout and TalkBack behavior still need a device check.
- The document pickers are system SAF screens: their layout and behavior depend
  on the device's installed document provider. Only the menu callbacks, file IO
  and accessible labels are covered by JVM/Robolectric tests; both pickers and
  TalkBack still need a manual device check.
- OPML export uses `text/x-opml` with a `.opml` suggested filename. There is no
  automatic `application/xml` fallback: SAF does not distinguish a provider
  rejecting the MIME type from the user cancelling, so retrying would re-prompt
  after every cancellation (see `DECISIONS.md`).
- Background downloads use a data-sync foreground service. On recent Android
  versions such services are time-capped (about 6 hours in 24 while the app is
  backgrounded) and Doze/battery optimizations can delay work, so the ~2.59 GB
  model download may be interrupted on a slow connection. Transfers resume
  from the last `.part` offset on the next launch; there is no checksum, only
  an expected byte count for the model and a non-empty result for episodes.
- `POST_NOTIFICATIONS` is requested once, after a rationale popup. If the user
  denies it, downloads still run but no completion notification appears, and
  the app never asks again. The rationale is global: the first download of
  either kind consumes it.
- Completed podcast episodes are stored in internal app storage and played from
  a local file; there is no user-visible download manager, no quota on total
  downloaded bytes, and no way to open the files outside the app. Downloaded
  files are deleted with their article by retention or by an explicit remove
  action, and are lost when the app is uninstalled because backup is disabled.
- The episode completion notification opens the article through an activity
  extra. The extra is cleared after use, but a process death between posting
  the notification and handling the tap can still lose the navigation.
- Downloads add WorkManager, which brings its own `ACCESS_NETWORK_STATE`,
  `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED` declarations through its library
  manifest. Feedbil itself still does not observe connectivity and has no
  offline banner.
- The download worker and its foreground-notification behavior are covered by
  JVM/Robolectric tests for the downloader, repository, notifications and
  mapping, but real background execution, notification taps, offline playback
  and TalkBack need a manual device check by the user.
- Background sync runs only while the app has network connectivity and is not
  force-stopped. OEM battery restrictions (confirmed on Samsung One UI) can
  suppress the job even without a force-stop or reboot: Feedbil must be set to
  "Sem restrições" and kept out of sleeping-app lists. The settings page shows a
  warning on activation, but the app cannot detect those restrictions itself.
  It posts no notification on a failed run, on zero surviving
  new articles, or when the notification permission/channel is disabled. A
  manual refresh that consumes the new articles first leaves the background run
  with nothing to announce. While background sync is on the launch refresh is
  skipped, so a cold launch shows stored articles; the first scheduled run is a
  full interval after enabling and a failed run is not retried at launch. Tag
  names are derived from feeds
  (tags belong to feeds, not articles), so several articles in one tagged feed
  share the same tag in the notification. Exact timing, Doze delay, reboot,
  notification sound/tap, permission denial and TalkBack need a device check.
  Changing the interval uses `REPLACE`, which can cancel a refresh already in
  flight. Keeping periodic work pending also keeps WorkManager's boot receiver
  active; because the app declares a media-playback foreground service, verify
  podcast playback after a reboot with sync enabled (Android can block
  restricted foreground services started from a boot-originated process). A
  permanently denied notification permission only produces a snackbar; there is
  no shortcut to Android's app settings from the sync page.

- Daily recommendations are opt-in from Settings. A denial of
  `POST_NOTIFICATIONS` leaves the feature off and is never re-prompted; the user
  must grant the permission in system settings before turning it back on. Before
  Android 13 the permission does not exist, so the app-level notification switch
  is used instead. If the permission is revoked, app notifications are turned
  off, or the "Recomendação diária" channel is disabled, the run skips inference
  and posts nothing; the Settings switch can still read "Ativada". The
  embedding model (~165 MB) is downloaded only after enablement; the deferred
  user-provided file fallback means an unavailable anonymous download leaves
  ranking with no vectors. Embedding input is capped at 320 characters (prefix
  included) to stay below the model's 128-token signature limit, so long articles
  are indexed from an excerpt rather than their full text. The summary model
  (~2.6 GB) is never auto-downloaded here, so slots without it are skipped.
  Users may save up to ten daily times, at least 30 minutes apart; schedules are
  editable while the feature is off. Each occurrence is an independent
  best-effort WorkManager request: Doze, reboot and force-stop can delay it, and
  a slot delayed past the next configured time is skipped rather than delivered
  late. Retries follow the slot grid every 30 minutes and stop at 2h30 or 30
  minutes before the next slot, whichever is earlier. A 23:30 slot can finish
  after midnight with a "Boa noite" greeting; the next day's occurrence is
  separate. Several slots can leave several notifications in the shade, with no
  grouping. Every slot performs the existing best-effort refresh and up to ten
  embedding computations, so the network and inference cost grows with the
  number of schedules. An absent summary model is terminal and a revoked
  permission skips inference entirely. Progress is derived from the
  recommendation rows inside the slot window; a pending row whose article was
  read or deleted is retired, and undelivered rows older than 2h30 are deleted
  at startup and before each slot run. Delivery is marked before posting, so a
  process death in that gap
  loses the notification rather than allowing a repeat; a refused post clears
  the mark for a retry inside the slot window. Skip reasons are typed results
  and log lines, not stored rows. A timezone-id change re-targets pending work on
  the next launch; a running attempt finishes in the old zone, and a DST gap or
  overlap is resolved per occurrence (a spring-forward collision delivers once).
  Cold/warm/background notification taps, the back stack, TalkBack, the time
  dialog and actual multi-slot delivery under Doze still need a device check.

- Article search is hybrid. The text pass strips markup and entities and
  indexes a bounded title and excerpt (300 and 600 characters), not the full
  article body, and it deliberately ignores the active feed/tag filter. The
  semantic pass needs cached vectors and uses the same 320-character excerpt as
  the daily cache; the bounded backfill runs at app start, after a successful
  refresh and after the embedding model becomes ready, but only while the app
  process is alive, so a large existing library improves over several sessions.
  A semantic query can wait behind the batch that is currently being indexed
  (up to 10 articles). The cosine-only result floor (0.78), the weights and the
  six-related cap are provisional until real pt-BR queries are checked on a
  device. Text results never wait for the model; a missing or dismissed model
  prompt leaves search text-only. Each semantic query loads the embedding
  engine once, so the first pass after a pause adds roughly a second of native
  work after the debounce. Text tokens are optimized for Latin scripts; letters
  that do not decompose (for example ø or ł) and non-Latin scripts are not
  searched reliably. TalkBack, font scaling, keyboard behavior and the
  search-field layout still need a device check.
