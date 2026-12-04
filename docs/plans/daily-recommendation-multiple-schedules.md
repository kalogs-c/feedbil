# Daily recommendations: multiple custom schedules

**Status:** Implemented 2026-12-04; device review pending.

**Supersedes:** the completed 2026-11-23 one-time 08:30 recommendation plan.
That plan's implementation history remains in `docs/changelog.md` and git
history.

**Product goal:** let the user choose several times per day. Every schedule
repeats daily and sends its own on-device recommendation notification. The
notification greeting follows the actual delivery time:

- 03:00–12:59 → **Bom dia Feedbil**
- 13:00–18:59 → **Boa tarde Feedbil**
- 19:00–02:59 → **Boa noite Feedbil**

This deliberately replaces the old one-recommendation-per-local-day contract
with **one recommendation per schedule occurrence per local day**.

## Decisions already made by the user

- Multiple schedules, each schedule notifies. Every schedule repeats every day.
- Time precision is hour and minute.
- Schedules are editable while the feature switch is off.
- Greeting uses the actual delivery time, not the configured slot time.
- Retries: every 30 minutes, at most 2h30 after that slot, and never inside
  30 minutes before the next configured slot. Examples:
  - 08:30 with next slot 11:00 → last retry 10:30.
  - 08:30 with next slot 10:00 → last retry 09:30.
- UI: an **Adicionar horário** row like “Anexar a feeds” in the tag edit
  screen, with the saved schedules listed below.
- Changing a time means remove it and add the new one. In-place editing is out
  of scope unless requested later.

## Decision gate before code

This feature changes binding decisions and the old plan’s scope:

- D9 currently says one isolated 08:30 chain and at most one recommendation per
  local day.
- D11 currently fixes the retry cut-off at 11:00.
- The old daily-recommendation plan explicitly listed “multiple recommendations
  per day” as out of scope.

Before implementation, record a new decision (proposed **D14 — multiple daily
recommendation schedules**) and mark D9/D11 as partly superseded in their files
and in `DECISIONS.md`. The decision must state:

- one recommendation per schedule occurrence per local day;
- each schedule has an independent WorkManager work item;
- retries are independent and follow the rule above;
- the greeting uses actual delivery time;
- the old one-chain/08:30/11:00 contracts are replaced.

Do not implement before this decision is approved.

## Out of scope

- Per-schedule weekdays; every schedule runs every day.
- Editing a schedule in place; remove + add.
- Notification grouping or a summary notification.
- A recommendation history screen.
- New AI models or remote inference.
- Room schema changes. The recommendation table keeps one row per article;
  this plan derives slot progress from `selectedAt` and deletes unretrievable
  pending rows. The exported schema stays at v11.

## Why this shape (review outcomes)

The first draft used one shared WorkManager chain, per-slot day state in
`SharedPreferences`, and a global pending recovery. Two reviews found that
would not meet the requirement and would add avoidable state:

- One chain serializes slots, so a delayed 08:30 run can swallow 11:00.
  **Fix:** independent work per schedule occurrence.
- Global pending recovery lets a later slot deliver an earlier slot’s
  selection and consume itself. A read or deleted article can then block every
  later slot. **Fix:** scope pending work to the current slot and delete a
  pending row when its article is read or missing.
- A per-slot date map is non-atomic and clobbers state across midnight.
  **Fix:** remove the day-state store entirely; derive “pending” and “already
  processed” from the existing recommendations rows.
- A fixed 11:00 cut-off closes every afternoon and evening slot.
  **Fix:** the worker computes a deadline per slot.
- Completion-time retries drift. **Fix:** align retries to the slot grid.
- `APPEND` chains can branch after a re-executed worker. **Fix:** enqueue each
  attempt as a uniquely named one-time work with `KEEP`.
- The title is fixed at construction. **Fix:** resolve the greeting at delivery.
- The worker’s target date can be lost across midnight. **Fix:** carry the
  original slot target and the attempt target as epochs; do not reconstruct the
  date from the delay.

## Architecture

### 1. Schedule storage

Extend `DailyRecommendationSettingsStore`:

- `schedules(): List<LocalTime>`
- `setSchedules(schedules: List<LocalTime>)`

Store one CSV preference in `feedbil_settings`, for example
`daily_recommendation_schedules = "08:30,12:00,20:00"`.

On read:

- split, parse with `LocalTime.parse`, drop malformed values;
- normalize to minute precision;
- `distinct().sorted()`;
- fall back to `[08:30]` when the key is absent, empty or corrupt.

On write, apply the same normalization. The UI guards against removing the
last schedule, and the store also falls back to 08:30 if an empty list reaches
it.

### 2. Independent work per schedule occurrence

Do **not** keep one chain for all schedules and do **not** use
`ExistingWorkPolicy.APPEND`.

Each attempt is one unique one-time work:

- name: `feedbil_daily_<slotMinutes>_<attemptTargetEpochMillis>`
- policy: `KEEP`
- common tag: `feedbil_daily_recommendation`
- input: `slotMinutes`, `slotTargetEpochMillis`, `attemptTargetEpochMillis`

`KEEP` makes repeated app starts, repeated sync calls and a re-executed worker
idempotent: the same attempt cannot be enqueued twice, and there is no append
branch to corrupt.

`DailyRecommendationScheduler` becomes:

```kotlin
interface DailyRecommendationScheduler {
    /** Enqueue the next future occurrence of every current schedule. */
    fun sync()

    /** Enqueue one attempt for one slot occurrence. */
    fun enqueue(
        slotMinutes: Int,
        slotTargetEpochMillis: Long,
        attemptTargetEpochMillis: Long,
    )

    /** Disable path and legacy-chain cleanup. */
    fun cancelAll()
}
```

`sync()`:

- cancels the legacy unique work name `feedbil_daily_recommendation` once;
- for each current schedule, computes the next occurrence strictly after now
  and enqueues it with `KEEP`;
- records the last synced zone id (one preference key) with `commit()`.

On a zone-id change:

- cancel daily work that is still `ENQUEUED`/`BLOCKED` (not `RUNNING`);
- re-run `sync()` in the new zone.

A running attempt is left to finish, preserving the D9 “do not cancel a due or
running request” intent. A stale old-zone attempt that is still running may
finish once; it is not retried.

No per-slot target/generation store is needed. WorkManager already persists
the pending unique works, and the unique name is the idempotency key.

### 3. Worker

`DailyRecommendationWorker` reads the three input values and:

1. If the feature is disabled, return `Result.success()`.
2. If `slotMinutes` is no longer in the current schedules, return
   `Result.success()` with no successor. This makes remove and time-edit
   self-retiring.
3. If the slot is still present, compute:
   - `slotTarget` = the selected occurrence epoch;
   - `attemptTarget` = this attempt’s epoch;
   - `nextConfiguredSlot` = the next configured slot after `slotMinutes`
     (today, or tomorrow’s first);
   - `retryDeadline` = min(`slotTarget + 2h30`, `nextConfiguredSlot - 30m`).
4. If this is a retry (`attemptTarget > slotTarget`) and `now > retryDeadline`,
   skip the run.
5. If the first attempt starts after `slotTarget + 2h30`, skip the run.
6. Otherwise run the service with `slotTargetEpochMillis`.
7. Re-check that the slot still exists before posting a notification.
8. Decide the successor:
   - retryable result and a grid point `slotTarget + n*30m` exists with
     `now < point <= retryDeadline` → enqueue that point for the same slot;
   - otherwise → enqueue the next occurrence of the same slot (next local day)
     if the slot still exists.

Retries are aligned to the slot grid, not `now + 30m`. A run finishing at
08:31 retries at 09:00, 09:30, 10:00, 10:30; it does not drift to 10:31.
The initial attempt is always allowed inside the 2h30 window even when the next
slot is very close; the 30-minute buffer only limits retries.

A retry keeps the original `slotTarget`, so a 23:30 slot can legitimately
finish at 00:10 with a “Boa noite” title. No date string is carried or
reconstructed from the delay.

### 4. Service

`DailyRecommendationService.run(slotTargetEpochMillis)` no longer uses a day
store, a fixed hour cut-off, or `isSameDay`.

- **Pending recovery for this slot:** an undelivered, unopened row with
  `selectedAt >= slotTarget && selectedAt <= now` and a non-blank explanation.
  Before returning `Ready`, verify the article still exists and is unread. If it
  is missing or read, delete the row and continue ranking.
- **Already processed for this slot:** any row with
  `selectedAt >= slotTarget && selectedAt <= now` and a delivered or opened
  timestamp. Return `Skipped(ALREADY_PROCESSED_FOR_SLOT)`.
- Otherwise run the existing refresh/profile/embeddings/ranking/explanation
  pipeline and record the row.

Remove:

- `DailyRecommendationDayStore` and `DailyRecommendationPreferences`;
- `DailyRunState`;
- `retryCutoffHour`, `canRetry`, `isSameDay`;
- `DAY_WINDOW_CLOSED` from the service result.

Rename `ALREADY_PROCESSED_TODAY` to `ALREADY_PROCESSED_FOR_SLOT`.
`SUMMARY_MODEL_UNAVAILABLE` remains terminal.

Add `RecommendationRepository.delete(articleId)` and a DAO
`DELETE FROM recommendations WHERE articleId = :articleId`, used only to retire
a pending row whose article is read or deleted. No schema change.

Startup cleanup changes from “before the start of today” to a rolling
`now - 2h30` cutoff, so a late-night pending row is not deleted before its retry
window ends.

### 5. Delivery and greeting

- Add `DailyGreeting { MORNING, AFTERNOON, EVENING }` with a pure
  `forHour(hour)` resolver.
- `DailyRecommendationDelivery` takes `titleForNow: () -> String` instead of a
  fixed `title`.
- `AppContainer` supplies a lambda using `clock()`, `ZoneId.systemDefault()`,
  the greeting resolver and the three title resources.
- Add `Boa tarde Feedbil` and `Boa noite Feedbil`; rename the existing morning
  title resource for clarity.

The existing channel, per-article notification id and tap navigation are
unchanged. Multiple schedules can leave multiple notifications in the shade;
this is intentional and will be documented. No grouping in this scope.

### 6. UI

Daily recommendation settings page:

- top bar keeps the back button and the on/off switch;
- body scrolls;
- description uses “horários escolhidos” and plural suggestions;
- **Adicionar horário** row copied from the 48 dp “Anexar a feeds” row in
  `TagFormScreen`: primary-colored text, spacer, `Icons.Filled.Add`;
- saved schedules below as `ListItem` rows:
  - headline: `HH:mm`;
  - supporting text: “Todos os dias”;
  - trailing delete icon with content description “Remover horário 08:30”;
  - delete hidden when only one schedule remains, with supporting copy that
    at least one schedule is required;
- add/open dialog:
  - Material3 `TimeInput` (compact keyboard fields) inside a scrollable
    `AlertDialog`, 24-hour format;
  - title “Adicionar horário”;
  - Salvar/Cancelar;
  - inline duplicate error “Este horário já foi adicionado.” and disabled save;
  - initial time from `LocalTime.now()`;
- schedules remain editable while the feature is off;
- test tags for the add row, each schedule row, each delete action and the
  dialog.

`DailyRecommendationSettingsViewModel` gains:

- `schedules: List<LocalTime>` in the UI state;
- `addSchedule(time)`, `removeSchedule(time)`, both deduping and sorting;
- `removeSchedule` refuses to remove the last entry;
- when enabled, adding/removing calls `scheduler.sync()`;
- enabling calls `sync()`; disabling calls `cancelAll()`.

Main Settings page:

- pass `schedules` through `FeedbilNavHost` to `SettingsScreen`;
- summary uses a pt-BR plural: “Ativada · 1 horário” / “Ativada · 2 horários”;
  same count when disabled.

### 7. Strings

Add or update:

- `settings_daily_recommendation_add_time` — “Adicionar horário”
- `settings_daily_recommendation_time_dialog_title` — “Adicionar horário”
- `settings_daily_recommendation_time_duplicate` — “Este horário já foi adicionado.”
- `settings_daily_recommendation_every_day` — “Todos os dias”
- `settings_daily_recommendation_remove_time` — “Remover horário %1$s”
- `settings_daily_recommendation_last_schedule` — “Mantenha pelo menos um horário.”
- `settings_daily_recommendation_schedule_count` — plural, “%d horário” / “%d horários”
- `daily_recommendation_title_morning` — “Bom dia Feedbil”
- `daily_recommendation_title_afternoon` — “Boa tarde Feedbil”
- `daily_recommendation_title_evening` — “Boa noite Feedbil”
- update `settings_daily_recommendation_description` and the rationale to the
  plural/schedule wording.

## Implementation steps

Each step must leave the app buildable and add deterministic JVM tests.

- [x] **Step 1 — Decision and scope.**
  Record D14, mark D9/D11 partly superseded, update `DECISIONS.md`, and replace
  the old plan’s “multiple recommendations per day” scope statement.
  **Verify:** documentation review only; no code.

- [x] **Step 2 — Schedule storage and remove the day store.**
  Add the CSV schedule list to `DailyRecommendationSettingsStore`. Delete
  `DailyRecommendationDayStore`/`DailyRecommendationPreferences` and their
  wiring. Change startup cleanup to the rolling 2h30 cutoff.
  **Verify:** store tests for default/sort/dedupe/malformed/empty; service
  tests no longer need a fake day store; migration of old preference keys is
  harmless; full suite compiles.

- [x] **Step 3 — Independent per-slot scheduler.**
  Replace the single chain with unique per-attempt work (`KEEP`), add
  `sync`/`enqueue`/`cancelAll`, the common tag, the legacy-chain cancel and the
  zone-change reconciliation. Add tests for idempotent sync, add/remove,
  duplicate enqueue, cancel-all and legacy cleanup.

- [x] **Step 4 — Worker and retry policy.**
  Carry slot/attempt epochs, implement the deadline, grid-aligned retries,
  next-occurrence scheduling, removed-slot self-retirement and the pre-delivery
  slot re-check. Add the pure schedule policy tests and worker tests.

- [x] **Step 5 — Service slot scoping.**
  Implement pending/processed derivation from recommendations, retire
  read/deleted pending rows, delete the day store and old cut-off, and add
  `RecommendationRepository.delete`.
  **Verify:** slot A does not block slot B; a read/deleted pending row is
  retired; two concurrent runs cannot record twice; full suite.

- [x] **Step 6 — Greeting.**
  Add `DailyGreeting`, the title provider, the three strings and boundary
  tests. **Verify:** 02:59/03:00, 12:59/13:00, 18:59/19:00, 23:59/00:00 and a
  zone change; `DailyRecommendationDeliveryTest` updated.

- [x] **Step 7 — Settings UI.**
  Add the add row, schedule list, delete guard, duplicate dialog, summary
  count and VM actions. **Verify:** Compose tests for add/dialog/duplicate/
  delete/last-guard/summary, TalkBack and 1.3×/2× font scaling.

- [ ] **Step 8 — Tests, documentation and device review.**
  Run the full JVM suite, assemble debug/release, update `LIMITATIONS.md`
  (multiple notifications, cost, Doze, timezone, candidate pool), `STATE.md`
  and `docs/changelog.md`. The user runs the device checklist.

## Edge-case acceptance matrix

| Situation | Required behavior |
| --- | --- |
| Two schedules, 08:30 and 20:00 | Two independent work items; each runs even if the other is late or retrying. |
| Add a schedule while enabled | The new slot is scheduled from its next occurrence; existing slots are untouched. |
| Remove a schedule | Its pending work may run once, sees the slot is gone and exits without posting or rescheduling. |
| Change a time | Remove + add; the old slot self-retires and the new slot is scheduled. |
| 08:30 fails, next slot 11:00 | Retries 09:00, 09:30, 10:00, 10:30; then 11:00 runs. |
| 08:30 fails, next slot 10:00 | Retries 09:00, 09:30; then 10:00 runs. |
| 08:30 fails, no later slot today | Retries until 10:30 or 11:00 depending on the grid; next occurrence is tomorrow 08:30. |
| 23:30 fails | May retry after midnight until 02:00 with a “Boa noite” title; the next day’s 23:30 is a separate occurrence. |
| Worker delayed past the slot window | Skip and enqueue the next day’s occurrence; do not deliver a stale slot. |
| Pending selection from 08:30 | Only the 08:30 slot recovers it; a later slot ranks its own recommendation. |
| Pending article read or deleted | Delete the pending row and rank a fresh recommendation for the same slot. |
| Notification permission/channel blocked | Skip inference for that attempt and keep the slot chain; no notification. |
| Disable | Cancel all daily work; schedules remain stored. |
| Enable | Sync the next occurrence for every saved schedule. |
| Timezone-id change | Pending (non-running) daily work is re-targeted on the next start; a running attempt finishes. |
| DST gap/overlap | Resolve each slot with the zone rules; dedupe equal instants; use the earlier overlap occurrence. |
| App upgrade | Cancel the legacy single chain; old `daily_recommendation_date/state` keys are ignored; one default 08:30 schedule is used. |
| Multiple notifications | Separate per-article notifications; no grouping in this scope. |

## Testing

- **Settings store:** default, CSV parse, malformed/empty fallback, sort,
  dedupe, minute precision, survive a new instance, add/remove while off.
- **Scheduler:** idempotent `sync`, unique-name `KEEP`, add/remove, duplicate
  enqueue, common-tag cancel, legacy cancel, zone change, old-work self-retire.
- **Policy/calculator:** next occurrence from a list, exactly now, next day,
  grid retries, 2h30 and next-slot boundaries, 23:30 crossing midnight,
  spring-forward collision, fall-back overlap, unsorted input.
- **Worker:** first attempt, retry, terminal skip, delivery failure, disabled,
  removed slot, stale target, target crossing midnight, pre-delivery removal,
  exactly one successor on every path.
- **Service:** slot A does not block slot B; pending scoped to the slot;
  read/deleted pending retired; two runs cannot record twice; history
  exclusion; no day store.
- **Delivery/greeting:** all hour boundaries, actual delivery time, zone
  change, three title resources.
- **UI/VM:** add, duplicate, delete, last-removal guard, editing while off,
  summary plural, TalkBack/large font.
- Run `./gradlew testDebugUnitTest` and assemble debug/release APKs. Do not
  claim a device check without running it.

## Open questions

- Maximum number of schedules: no hard cap is planned. Recommend a cap of 10
  to bound daily refreshes, inference and notification noise; confirm.
- `TimeInput` vs the Material3 dial: `TimeInput` is smaller and easier for
  TalkBack. Confirm the preference on device.
- Notification grouping: separate notifications are intentional. A grouped
  summary can be a later presentation change.
- Refresh cost: each slot performs the existing best-effort refresh. If device
  testing shows battery/network cost, add a “skip refresh if fetched within the
  last 30 minutes” rule later.

## Documentation to update when approved

- New `docs/decisions/2026-12-04-daily-recommendation-multiple-schedules.md`
  (D14), plus the `DECISIONS.md` index line.
- Mark D9/D11 as partly superseded in their decision files and index lines.
- Replace the old plan’s “multiple recommendations per day” out-of-scope line
  with this plan.
- `LIMITATIONS.md`: multiple notifications, per-slot retries, 2h30/next-slot
  window, late-night delivery, independent work, candidate-pool consumption,
  timezone behavior and refresh cost.
- `STATE.md` when implementation starts/ends; `docs/changelog.md` only when the
  feature is complete.
