# Share image previews

Contact sheets of the **real** share image: the app's own `ShareCard` composable (the code that the app captures
into the PNG) rendered on the JVM with synthetic but realistic data. They are not mock-ups. Use them to judge how
every sport's scene sits next to the map, the text panel and the attribution pill without having done the sport.

| Sheet | What |
|---|---|
| `story-map.png` | Story 9:16 with the map card, Sunset style, every sport with a scene |
| `story-nomap.png` | Story 9:16 without a map |
| `post-map.png` | Post 4:5 with the map card |
| `post-nomap.png` | Post 4:5 without a map |
| `night.png` | Post 4:5 without a map, Night style |

The map is a flat stand-in drawn by the test, not a MapLibre snapshot (no network in the test). The data is synthetic
("Lagoon Bay", a made-up loop); the sports and metrics are in `SharePreviewRenderTest` (`PreviewSport`).

## How they are made

1. `android/app/src/test/.../feature/share/SharePreviewRenderTest.kt` renders every case with Robolectric's
   native graphics (`captureToImage`) into `app/build/share-previews/`, and writes `layout.csv` with the measured
   rows of the text panel and the pill. It is excluded from the normal unit-test run.
2. `make_sheets.py` builds the sheets (Pillow).
3. The **Share previews** workflow (`.github/workflows/share-previews.yml`) does both on every change to the share
   image or the scenes (or by hand) and uploads them as an artifact; on `main` it also force-pushes them to the
   output-only branch `share-previews-output`. Copy them here from that branch when they change:

```text
git fetch origin share-previews-output
git checkout FETCH_HEAD -- story-map.png story-nomap.png post-map.png post-nomap.png night.png  # into this folder
```

Locally (needs the Android SDK): `gradle :app:testDebugUnitTest --tests '*SharePreviewRenderTest*' -PsharePreviews`
in `android`, then `python3 make_sheets.py ../../android/app/build/share-previews .` from here.

## Composition rules the sheets show

The scene's **subject group** (the figure with its boat, rope and wake crest, kite and lines, sail, wing, splash or
bike; `sportSubject`, generated with the scenes) is placed by `shareScenePlacement` (`ShareModel.kt`,
docs/ux-activity-extras.md §3.2): whole inside the free band (above the panel without a map, under the pill with
one), centred across the image, shrunk only when it would not fit (sail, kite and wing in the post with a map).
`ShareSceneCompositionTest` checks every sport × format × map choice against the measured panel and pill rows.
