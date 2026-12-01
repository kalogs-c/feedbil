# 2026-11-30 — OLED-first Vantage theme adaptation

**Status:** Active

**Decision:** Feedbil adapts the Vantage visual language to Jetpack Compose
instead of porting its website layout. The app keeps its always-dark,
true-black background and main surface. Vantage blue-black tones are used only
for grouped and elevated surfaces. Steel text and hairlines replace the old
neutral gray structure, while the app's original mint remains the single
primary signal for actions, active controls and unread/new state.

Geologica is bundled as a variable font so the app works offline. Display and
headline roles use its 300 weight with the sharpened `SHRP` axis; reading and
UI text use 400 weight with soft corners. Surfaces stay flat with no colored
elevation tint. The theme uses 4 dp corners for panels and fields, while
Material controls keep their pill shape. User-assigned tag colours and error
colours remain semantic exceptions.

The Vantage point cloud, scan sweep and corner-tick decoration are omitted.
Feed imagery stays content-first rather than being presented as measured data.

**Alternatives considered:**

1. Faithful blue-black Vantage base. Visually closer to the reference, but it
   would replace the approved true-black OLED base and spend power on a large
   non-black background.
2. Tokens and typography only. Smaller change, but it would leave Material
   component shapes and the old type scale visibly unrelated to Vantage.
3. Downloadable Geologica at runtime. Avoids bundling bytes, but adds a network
   dependency and a fallback state to an offline-first reader. Rejected in
   favour of a 341 KiB bundled font and its OFL licence.

**Rationale:** The user chose the OLED-first direction after comparing it with
a faithful port. It preserves the product's OLED constraint while making the
app recognisably Vantage through its blue-black containers, steel ink,
hairlines, sharpened Geologica display type and one strong accent. Bundling the
font keeps typography deterministic and offline.

**Revision (2026-11-30):** After device review, the user rejected the chromatic
lime primary and restored the previous mint (`#9CD3B3` with `#073822`
foreground). The search field also returned to a fully transparent treatment,
filter chips returned to their previous 32 dp layout and 8 dp gaps, and the
hero corner frame was removed. The Vantage surfaces, typography and hairlines
remain.

**Consequences:** The 2026-11-21 completed-palette values are partly superseded
by the Vantage surfaces and steel roles; its explicit-role rule remains active.
The 2026-11-18 always-dark, true-black and muted-accent rules remain active.
`FeedbilTheme` supplies the full Vantage type scale and shapes, and the reader
screens add their own Vantage geometry: hairline controls, list bands and
quieter article blocks. Management, settings and podcast surfaces still use
the shared theme without bespoke Vantage components.
Contrast tests cover the critical text and control pairs. The Geologica OFL
licence ships in `app/src/main/assets/licenses/`.
