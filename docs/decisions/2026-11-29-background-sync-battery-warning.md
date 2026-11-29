# 2026-11-29 — Battery warning when enabling background sync

**Status:** Approved.

**Decision:** Turning the background-sync switch from off to on shows an
informational pt-BR `AlertDialog` titled "Bateria e sincronização". Its body
explains that battery optimisation can stop sync while the app is closed and
asks for Feedbil to be set to "Sem restrições" and kept out of sleeping-app
lists. Two actions are offered: "Entendi" dismisses the dialog, and "Abrir
bateria" starts `Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, falling
back to the app's details page if the OEM omits that screen. The warning is
shown on every activation, not once ever, and does not change sync settings or
the WorkManager schedule.

**Alternatives considered:**

1. One-tap exemption via `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and
   `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — still requires the user to
   tap Allow, needs a manifest permission Android discourages for most apps,
   and can be ignored or redirected by OEMs.
2. Text-only warning without a settings shortcut — simpler, but leaves the user
   to find the OEM-specific setting unaided.
3. Conditional warning based on `PowerManager.isIgnoringBatteryOptimizations()`
   — would not detect One UI's separate sleeping-app list, so it could stay
   silent for exactly the confirmed failure case.

**Rationale:** A device test confirmed that Samsung One UI's battery
restriction suppressed the periodic WorkManager job even without a force-stop
or reboot; setting the app to "Unrestricted" fixed it. OEM power restrictions
are invisible to the app and can stop background work without any error, so a
reliable warning on activation is preferred over a conditional one. The
allowlist intent needs no new permission and lands the user on the setting that
was proven to matter.

**Consequences:** Users on stock Android also see the warning, which is a minor
repetition on each activation. The dialog does not itself change any battery
setting, and its text cannot detect whether a device is currently restricting
the app. Worker and scheduler behavior are unchanged. Device verification of
the dialog, the settings shortcut, TalkBack and large font scaling remains with
the user.
