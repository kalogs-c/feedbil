# 2026-11-21 — Player affordances after the second device review

**Status:** Active

Two visual refinements approved after the user tested the enhancements:

1. **Inline timestamps look tappable.** `ArticleText` applies the theme primary
   colour **and an underline** to ranges carrying the timestamp annotation.
   Colour alone was rejected because it would be the only signal that the text
   is interactive. The pure formatter still only adds the annotation; the
   styling is applied at render time where the theme is available.
2. **Simple thin progress bar.** The existing Material3 Slider stays mounted
   (so gestures and semantics are never interrupted) but its track slot always
   renders the original `LinearProgressIndicator`: a primary played portion over
   a surfaceVariant remainder, 4.dp, with no visible thumb. The thumb slot is a
   1.dp spacer. An earlier version grew the bar and revealed a thumb on press;
   the user removed that as unnecessary once they saw it on a device.

**Alternatives considered:** a colour-only timestamp style; a background chip
inside sentences; swapping to a separate thin bar and slider composable (would
break an in-progress drag when the composable is replaced); a fully custom
canvas scrubber (more code and custom semantics).

**Rationale:** Both changes are purely presentational refinements to a player
the user already approved; they keep behaviour and accessibility intact.
