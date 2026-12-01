# 2026-11-21 — Complete the dark palette as a single source of truth

**Status:** Active; the mint/gray palette values are superseded by the
Vantage adaptation (2026-11-30). Explicit role coverage remains active.

**Decision:** `FeedbilColorScheme` in `ui/theme/Theme.kt` now sets every color
role used by the app's components explicitly from the palette in `Color.kt`.
The previously undefined container roles now alias the primary pair
(`primaryContainer = #9CD3B3`, `onPrimaryContainer = #073822`), so the feed
list's floating action button, the add-feed arrow and filled `Button`s all use
one accent tone instead of Material 3's purple-tinted dark defaults. Secondary
and tertiary containers, error roles, `outlineVariant`, the surface family used
by dialogs and menus, the inverse snackbar roles and `scrim` are defined as
well, so no component in the app silently picks up a library default. The 12
unused `*Fixed` roles still take library values. `FeedbilTheme` stays
parameterless; a future settings page can swap the scheme or the palette values
in one place without touching any screen.

**Alternatives considered:**

1. Recolor the two buttons in place with `primary`/`onPrimary` — pixel-identical
   to filled buttons, but leaves every container role undefined, so the same
   purple could leak into other components later.
2. Give the container roles a darker tonal green (`#24563E` / `#C6EED4`) —
   tried first. It removed the purple but, as the user observed on a device, the
   FAB and arrow were visibly different from filled buttons. Rejected in favor
   of one accent tone.
3. Override `containerColor`/`contentColor` on the FAB and arrow in their
   screens — same visible result, but the color choice would be duplicated in
   two screens and future configuration would have to touch screens too.
4. Introduce a palette data class and a `FeedbilTheme(accent = ...)` parameter
   now — ready for settings immediately, but adds API and indirection with no
   consumer until a settings page exists. Deferred: the `ColorScheme` is
   already the single source of truth.

**Rationale:** The user reported the two bottom buttons as purple while the
rest of the app is green. Material 3 fills unset roles with its purple-tinted
dark defaults (`FilledButtonTokens` uses `Primary`, while
`FabPrimaryContainerTokens` uses `PrimaryContainer`), so the fix belongs in the
theme, not in the screens. Completing the palette removed the purple; aligning
the container pair to the primary pair makes the two role families identical,
which is what the user asked for after the device check.

**Consequences:** The `primary`/`primaryContainer` tonal distinction is
intentionally flattened: any future component reading a container role gets the
same mint with 7.75:1 foreground contrast. Colored UI still follows
`MaterialTheme.colorScheme` exclusively, so future configuration is a scheme
swap inside `FeedbilTheme`. A theme test locks in both the explicit roles and
the equality of the two pairs. The accent is still fixed in code; there is no
in-app color setting yet, and manual device verification of the final match is
pending.
