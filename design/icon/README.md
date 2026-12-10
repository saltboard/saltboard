# App icon: "Wave & crossed boards"

A curling barrel wave over two crossed wakesurf boards (amber and coral) on a flat ocean-teal background. The wave is
the hero; the boards are smaller, slim and finless. Painted flat to match the app's Material 3 Expressive surfaces.
Described in `android/docs/design.md` §7. Original art, no third-party data: drawn by the scripts in `tools/`.

## Rules

- **Flat paint**: one fill per shape, no gradients, glows, shadows or translucent highlights; the VectorDrawables have
  no `aapt:attr` gradients. Background `#0C5272`, wave `#35C9D3` with a `#B5F5EC` lip, tube `#062A44`, opaque white
  whitewater line, boards amber `#FFB23F` and coral `#FF6B5B` with cream stringers.
- **Adaptive icon** (developer.android.com, "Adaptive icons"): 108 dp layers, key art inside the 66 dp safe zone
  (every shape within 32.6 dp of the centre), no baked-in shadow: the launcher adds the mask, motion and shadow.
- **Themed icon** (Android 13+): the `monochrome` layer is one colour with the board overlap, the tube and the
  stringers cut out, fitted into a 27 dp radius so it reads as a glyph on the tinted container.
- **Contrast** against the background (WCAG, non-text ≥ 3:1): wave 4.2:1, lip 7.0:1, amber 4.7:1, coral 3.0:1,
  stringers 7.9:1, whitewater 8.5:1; the tube (1.7:1) is a tonal accent inside the wave. `tools/preview.py` prints
  these numbers.

## Files

- `src/background.svg`, `src/foreground.svg`, `src/monochrome.svg`: the three 108×108 layers (as shipped).
- `previews/preview_dark.png`, `previews/preview_light.png`: the icon at 48 / 96 / 192 px in the circle, squircle and
  rounded-square masks on a dark and a light wallpaper, themed icons in two wallpaper tints, and a 48 px home-screen row.
- `previews/icon_512_{circle,squircle,rounded}.png`, `previews/themed_512.png` (themed light + dark).
- `tools/`: the generator.

| Tool | What |
|---|---|
| `icon.py` | Palette and composition; writes the three SVG layers |
| `compose.py` | Places the wave and the X of boards and fits them into the safe zone; themed-icon cut-outs |
| `wave.py` | The barrel wave silhouette, split into body, lip, tube and whitewater line |
| `geometry.py` | Board outline, placement, safe radius and shapely → smoothed SVG path |
| `preview.py` | Preview sheets and 512 px icons; prints the contrast table |
| `to_vd.py` | SVG layers → the app's adaptive-icon VectorDrawables |
| `vd_check.py` | Renders the VectorDrawables back to PNG for a visual check |

## Regenerate

Requirements: Python 3 with `shapely`, `cairosvg` and `Pillow` (`pip install shapely cairosvg pillow`); the Inter font
for the sheet labels.

```sh
cd design/icon/tools
python3 icon.py                       # ../src/*.svg
python3 preview.py                    # ../previews/*.png, prints contrast
python3 to_vd.py ../src ../../../android/app/src/main/res/drawable
python3 vd_check.py ../../../android/app/src/main/res/drawable /tmp/vd_check.png
```
