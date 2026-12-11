# Metric icons (surf vibe)

The metric icon family of `android/docs/design.md` §10.1: one glyph per metric, in the style of the app's other surf
glyphs (the surfer tab icon, the crossed boards, the coconut). Original art, drawn from scratch: no third-party icon
data, so nothing goes into `NOTICE`.

![Contact sheet](contact-sheet.png)

`contact-sheet.png`: every glyph at 48 px (duo-tone, then mono), then at real size (18 dp and 24 dp at 2x and 3x,
mono), in light and dark.

## Files

| File | What |
|---|---|
| `<glyph>-mono.svg` | One colour, 24 × 24, evenodd paths (exported by the generator) |
| `<glyph>-duo.svg` | The same with the accent (surf detail) at 45 % opacity |
| `coconut-mono.svg`, `coconut-light.svg`, `coconut-dark.svg` | The hand-drawn coconut with a straw (48 × 48): the Sweat loss glyph and its full-colour light/dark art |
| `contact-sheet.png` | The review sheet above |

## Regenerate

The source of the 24 × 24 glyphs is the generator (shapely geometry), not the SVGs. Requirements: Python 3 with
`shapely` and `cairosvg`.

```sh
python3 tools/generate_metric_icons.py --preview
```

It writes `android/app/src/generated/kotlin/io/github/saltboard/core/ui/vibe/MetricIcons.kt` (`MetricGlyph` with `mono` and
`duo` ImageVectors, plus `MetricIcons.CoconutLight` / `CoconutDark`), the SVGs and the contact sheet. Edit the
script, never the Kotlin. Which metric gets which glyph is hand-written in `MetricGlyphs.kt`, `StatGlyphs.kt` and
`ShareMetricGlyphs.kt` (unit-tested: no metric without a glyph, no glyph without a metric).

## Rules

- 24 × 24 grid, live area 2..22, 2-unit strokes with round caps (Material Symbols weight 400); legible at 18 dp.
- Meaning first, surf second: the standard symbol (heart, flame, bolt, battery, moon, stopwatch, gauge) carries the
  meaning; the surf detail (a sea line, a water level, sand ripples, a board) is the `accent` part, cut back 1 unit
  so it never touches the main shape.
- Colour only from the theme through `Icon(tint = …)`: `mono` for M3E icon slots, `duo` where the design already
  uses colour (Today rings and card headers, the metric detail hero).
