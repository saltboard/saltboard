# README screenshots

The images of the [README](../../README.md) and of its [translations](../readme). They come from the QA screenshots job, which
renders the real app with synthetic data only ([qa-screenshots.md](../../android/docs/qa-screenshots.md)): nothing in them
belongs to a real person, and no image is ever taken on a phone. Every image keeps the line "Data from Garmin", and an
image with a map keeps the map credit.

| Image | Shows |
|---|---|
| `today-light`, `today-dark` | Today |
| `trends-light`, `trends-dark` | Trends, a month with the calendar of the step goal |
| `activities-light`, `activities-dark` | Activities, with a different sport every day |
| `activity-light`, `activity-dark` | The detail of a wakesurf session; the map is the job's stand-in, without a basemap |
| `me-light`, `me-dark` | Me, with VO2max over three years |
| `share-image` | The image a shared run becomes (Story, Sunset); it looks the same in light and dark |

All are in English, in the app's default look, with metric units and a 24-hour clock, on a phone of 411 × 891 dp. The README
shows the light or the dark image by the reader's theme; a tap on it opens its file here, the light one of a pair, in full size.

## Making them again

After a visible change of these screens, or when asked:

1. Render the sets of [sets.json](sets.json) in one run of **Publish evidence** in the QA media repository
   ([Destinations](../../android/docs/qa-screenshots.md#destinations)), for the pull request that will hold the new images. From the
   repository root:

   ```sh
   docs/screenshots/update.py request <pull request> | gh api -X POST --input - \
     repos/saltboard/saltboard-qa-media/actions/workflows/publish-evidence.yml/dispatches
   ```

2. Look at every image of the evidence pull request (no placeholder, nothing cut off, the right screen) and merge it there.
3. Convert the PNGs of its folder to the images here: WebP, 720 px wide, at most 120 kB each. This needs Pillow
   (`pip install pillow`):

   ```sh
   docs/screenshots/update.py convert <folder with the PNGs>
   ```

4. Look at the result in the README. When an image shows something else than before, change its alternative text in
   every README ([rule](../../CONTRIBUTING.md#readme-and-its-translations)).

A screen is added or replaced in `sets.json`: a name, which is the image's file name, and the inputs in which it differs from
`inputs`. A run holds at most nine sets.
