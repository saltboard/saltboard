# Sport bands

The picture at the bottom of a water sport's activity stats card (`android/docs/design.md` §10,
`docs/ux-art.md` §6.2). Water sports get waves by default, and four of them a special picture. Original art, no
third-party data: every shape is drawn by the scripts in this folder.

| Sport | Decoration | Picture |
|---|---|---|
| Wakesurfing | `SportBand(Wakesurf)` | A wake boat heading left; behind its stern the surfer rides the face of the wake, ropeless |
| Wakeboarding | `SportBand(Wakeboard)` | A boat tows the rider, who is in the air above the wake, both hands on the handle |
| Kitesurfing | `SportBand(Kite)` | A crescent kite in the sky, its lines down to the rider slightly in the air |
| Surfing | `SportBand(Surf)` | A wave curling over from the right; the surfer rides its face |
| Windsurf, wingfoil, SUP, waterski | `Wave(Stats)` | The card wave (default for water sports) |
| Every other sport | `None` | A plain card |

## Previews

Open these to see every band without having done the sport. Each shows the stats card mock (mock numbers) at
three phone widths: 360, 412 and 600 dp screens (cards 328, 380 and 568 dp).

| File | What |
|---|---|
| `previews/bands-light.png`, `previews/bands-dark.png` | All four bands, the default wave and a plain card |
| `previews/band-wakesurf.png`, `band-wakeboard.png`, `band-kite.png`, `band-surf.png` | One band, light above dark, with the default wave under it for comparison |
| `previews/share-scenes.png` | The share image scenes of the same four sports (tropical light and dark, cool and cold water): the same riders as the bands |

The previews use the app's fallback colour scheme; with dynamic colour the band follows the wallpaper like the
wave. The same scenes in the header card and share images come from `design/sport-art/` (`figures.py` draws the
riders for both).

## How it works

- `bands.py`: the four scenes in a `width × 100` viewport (100 = the band height). Every shape has a **role**
  (`Back`, `Middle`, `Front`, `Foam`, `Ink`, `Accent`), never a colour: the app paints the roles from the theme
  (the card wave's tones and foam, a calm `primary` ink, a `tertiary` accent for the kite).
- `gen_kt.py`: writes `CardBandData.kt` (path data, roles, each scene's top row for the inset).
- `paint.py`: the app's sizing and colour rules ported for the previews; `preview.py` draws the sheets.

```text
python3 gen_kt.py && python3 preview.py
```

Requirements: Python 3 with shapely, cairosvg and Pillow. Never edit `CardBandData.kt` by hand.

## Adding a band

1. Draw the scene in `bands.py` (a function returning a `Band`, added to `BANDS`); keep the figure within the
   viewport, accents above the water (`check` asserts both) and local water shapes in `Front`, reaching row
   `EDGE_ROW` at their sides so they merge with the app's wave.
2. Add its key to `KIND` in `gen_kt.py`, an entry to `SportBandKind` and a line to
   `CardDecorationStrategy.sportBandFor`; regenerate and add it to the preview rows.
3. `CardBandTest` covers the inset, the scene's top, the accent rule and the contrast of every band.
