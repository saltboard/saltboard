# The invented town

A coastal town that does not exist, with a run around its marina and a wakesurf session along its beach, for the two README
screenshots with a map ([docs/screenshots](../../docs/screenshots/README.md)). Everything is drawn or computed by these
scripts: no map data is read, no real town is traced, and no recorded activity is used. The map has no names.

```sh
python3 design/town/make.py
```

It takes about a minute and a half, checks the drawing (roads cross water only on bridges, the run stays on the promenade, the
session on the water) and writes two fixtures into `android/app/src/test/resources/fixtures/`:

- `invented_town.json.gz`: the part of the town that the pictures can show, in whole metres, and the run;
- `fit_wakesurf_town_synthetic.zip`: the session as a FIT file, one position a second, written with
  [make_synthetic_fit.py](../../fixtures/fit/make_synthetic_fit.py).

The seed is fixed, so the same versions write the same bytes. Requirements: Python 3.13, NumPy 2.5.3 and Shapely 2.2.0 (GEOS
3.14.1); others can move a point by a metre.

| File | What |
|---|---|
| `shapes.py` | Curves, smooth noise, outlines |
| `ground.py` | Coast, marina, lakes, beach, piers, main roads, motorway and large parks, drawn by hand |
| `streets.py` | Local streets, roundabouts, bridges, promenades and paths |
| `houses.py` | Buildings by district, greens, woods, the golf course, the pontoons |
| `run.py` | The run: a loop on the promenade of both banks, from and to the square by a bridge |
| `wakesurf.py` | The session: five waves 125 to 340 m off the beach with a short drift between them, from the start of the first to the end of the last |
| `make.py` | The checks and the two files |

After a change: run `make.py`, put the new distance of the session into `FILE_TOTALS` (`SyntheticActivities.kt`), and run
`TownMapTest` and `TownTracksTest`, which check the written files. The app's tests draw the map (`TownMap.kt`).

Its colours, opacities and widths (`TownLook.kt`) are those of OpenFreeMap's styles `liberty` and `dark`, the ones the app's map
uses. Their designs are OSM Liberty, OSM Bright and Dark Matter, CC BY 4.0, by the authors that [NOTICE](../../NOTICE) names. The
drawing differs from them in this:

- no names, symbols or arrows; round line joins only;
- what the styles do only under zoom 13 is left out;
- light buildings stay flat from zoom 14 on, where the style draws them in 3D;
- no fill patterns: dark woods in the plain colour at the pattern's opacity, the light square for walkers in white;
- light piers have the colour of the land; the style has no layer of their own for them;
- the dark footbridge as a pier, as the style's path has the colour of the water.
