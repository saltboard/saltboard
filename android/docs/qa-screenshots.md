# QA screenshots

The **QA screenshots** workflow (`.github/workflows/qa-screenshots.yml`) renders one screen of the app with synthetic
data, in a chosen state, with chosen app settings and phone settings, and uploads the PNGs as a zip artifact. It saves
the manual work of checking a screen in many languages, font sizes and settings on a phone, and it never needs the
owner's own data: everything shown is made up.

It never runs on its own: the owner (or an agent through the REST API) starts it when needed. The rendering itself is
a callable workflow, `.github/workflows/qa-render.yml` ([below](#the-callable-render-qa-renderyml)), which the QA
media repository calls for its evidence ([Destinations](#destinations)).

## Running it

**Actions tab** → **QA screenshots** → **Run workflow**, choose the branch or tag to render under **Use workflow
from** and the inputs, **Run workflow**.

Through the REST API (the workflow file has to be on `main` for GitHub to accept a dispatch):

```sh
gh api -X POST repos/saltboard/saltboard/actions/workflows/qa-screenshots.yml/dispatches \
  -f ref=main -f 'inputs[screen]=week' -f 'inputs[languages]=en, ar' \
  -f 'inputs[system]=font_scale=1.0,2.0 screen=360x800 theme=light,dark'
```

### Inputs

| Input | What | Default |
|---|---|---|
| `screen` | The screen: `today`, `week`, `month`, `activities`, `activity-detail` (the newest activity), `metric-<metric>` (the metric detail of today, at its default range), `settings`, `language`, `licences`, `login`, `developer-options`, `network-log`, `network-log-entry` (the developer options and their network log with synthetic entries, below) | `today` |
| `data_set` | A synthetic data set (below) | `typical-day` |
| `state` | `loaded`, `loading`, `failed`, `offline`, `429`, `cold-start` (below) | `loaded` |
| `app_settings` | App settings as `key=value`, separated by commas or spaces, e.g. `use_translucent_bars=off, use_smooth_corners=off, units=imperial, clock_format=24h, surf_mode=on, show_weight=off` | none (the app's defaults) |
| `languages` | `all` (every shipped language), or a list of `en`, `pl`, `ar`, `ru`, `de`, `es`, `fr`, `zh-Hans`, `zh-Hant`, `ja`, `pt-BR`, `in` and the pseudo-locales `en-XA`, `ar-XB`. Right to left follows the language. | `all` |
| `system` | Phone settings as `key=value` items separated by spaces or `;`; a value may be a comma list (below) | `font_scale=1.0 screen=411x914 density=xxhdpi theme=light` |
| `publish` | Also push the PNGs to a new branch `qa-screenshots/<name>` | off |
| `branch_name` | `<name>` of that branch: letters, digits, `.`, `_`, `-`, at most 64 (no `.` first or last, no `..`, not ending in `.lock`) | `run-<run id>` |
| `mode` | `render`, or `cleanup` (delete `qa-screenshots/` branches) | `render` |
| `cleanup_older_than_days` | `cleanup` only: delete the `qa-screenshots/` branches whose commit is older than this many days; `0` deletes them all | `14` |

**App settings** are checked against the real preference keys of `AppPreferences` (read from the class, so every
current and future setting works, experimental ones such as `use_translucent_bars` and `use_smooth_corners` (smooth
corners, design.md §2.3) included): booleans take `on`/`off`
(or `true`/`false`), `units` takes `metric`/`imperial`, `clock_format` `system`/`12h`/`24h`, `last_tab` a tab name.
An unknown key or a wrong value fails the run with a message that lists every key and its type, and suggests the
closest key (`translucent_bars` → `use_translucent_bars`). Without `units`, the units follow the language's region (English
is shown with a US region, so imperial). A key that is not given keeps the app's default, so `use_translucent_bars` and
`use_smooth_corners` are on unless set to `off` (the plain M3E look).

**Phone settings** (`system`):

| Key | Values |
|---|---|
| `font_scale` | 0.85 to 2.0 (2.0 = 200 %), a list makes one screenshot each |
| `screen` | window size `WIDTHxHEIGHT` in dp, e.g. `320x640`, `360x800`, `411x914`, `600x960`, `840x1200` (tablet); a list |
| `density` | `mdpi`, `hdpi`, `xhdpi`, `xxhdpi`, `xxxhdpi` (one); the PNG is the window size times the density |
| `theme` | `light`, `dark`, or both |
| `battery_saver` | `on`/`off`: Battery Saver, which the translucent bars look reads (no blur) |
| `reduce_transparency` | `on`/`off`: the "Reduce transparency" accessibility setting, also read by the translucent bars look |

Every combination of language × font scale × window × theme is one screenshot; a run makes at most 200.

### Data sets

All values are computed from the date, relative to the day of the run, so the screens always show recent data; the
same day always gives the same numbers. Nothing comes from a real person: no names, no places, no real GPS tracks (the
synthetic FIT files' tracks are made up), and activity ids are small made-up numbers.

| Data set | What it shows |
|---|---|
| `typical-day` | Three years of everyday data; an activity every other day (run, walk, wakesurf, pool swim, strength, hike), today's once the morning is over |
| `empty-account` | A signed-in account without any data |
| `partly-loaded-period` | Typical data, but the sleep and HRV requests are not cached and never answer: those cards keep loading while the others show. With `offline` they fail with no connection, so those cards show their own "Couldn't load" while the others show the cached data |
| `vo2max-older-than-60-days` | The last VO2max estimate is 75 days old |
| `resting-hr-insight` | The resting heart rate is 8 bpm above usual for the last three days |
| `weigh-in-years-back` | One weigh-in only, about two and a half years back |
| `run-with-laps` | The newest activity is a run whose FIT file has laps |
| `wakesurf-session` | The newest activity is a wakesurf session |

The FIT files are the synthetic ones of `fixtures/fit/make_synthetic_fit.py`.

**Developer options.** `developer-options`, `network-log` and `network-log-entry` turn the developer options on
(#224). The job sends no HTTP request, so the network log is filled with synthetic entries (`SyntheticNetworkLog`):
basic entries with every status (2xx, 404, 429, 5xx, a network error, cache decisions, a failed load), then
extended ones, the newest an activity details 404 with a short made-up body, which `network-log-entry` opens. The
data set and state do not change these screens.

### States

| State | What Garmin and the cache answer |
|---|---|
| `loaded` | Everything is cached and fresh ("Updated 2 min ago") |
| `loading` | Nothing is cached and no request answers: the skeletons |
| `failed` | Nothing is cached and every request fails with HTTP 500 |
| `offline` | No connection: the cached data from three hours ago, marked offline |
| `429` | Nothing is cached and Garmin answers HTTP 429 (ten minutes' cool-down) |
| `cold-start` | The app opened again after a night: the cached data from ten hours ago at once, the refresh behind it in flight |

## Destinations

Every run produces the **artifact**; where the images go next depends on what they are for:

| Destination | For | Kept |
|---|---|---|
| **Artifact** (always) | Any look at a screen | 14 days |
| **Branch in this repository** (`publish`, below) | Images for other purposes: design work, a quick look from `main` without an issue, reuse elsewhere | Until `mode: cleanup` deletes it |
| **Evidence PR in the QA media repository** | QA evidence for a PR or an issue of this repository | For good, once reviewed and merged |

The QA media repository is **[`saltboard/saltboard-qa-media`](https://github.com/saltboard/saltboard-qa-media)**; this
is the one place in this repository that names it. It holds only reviewed screenshots from synthetic data, each tied to
a PR or an issue here. Its own workflow is started there (`workflow_dispatch`, with the PR or issue number): it calls
[`qa-render.yml`](#the-callable-render-qa-renderyml) of this repository without any token, opens an evidence PR in
the media repository and, after review, the squash merge puts the images on its `main`. Comments here link only to
files on that `main`, never to branches. The review flow, the folder structure and who merges are described in the
media repository's `README.md` and `AGENTS.md`.

## Output

- The job summary lists the inputs and the number of PNGs, or the input error.
- The artifact **`qa-screenshots-<run id>`** (a zip, kept 14 days) at the bottom of the run's page holds the PNGs,
  named by their choices: `<screen>_<data set>_<state>_<language>_fs<font %>_<width>x<height>_<theme>.png`, e.g.
  `week_typical-day_loaded_ar_fs200_360x800_dark.png`. The PNGs carry no metadata chunks (`tEXt`, `iTXt`, `zTXt`,
  `eXIf`, `tIME`, `gAMA`, `iCCP`), so two identical renders give byte-identical files.
- With **publish**, a second job pushes the same PNGs (and a README naming the run) to the new branch
  `qa-screenshots/<name>`, one commit by `qa-screenshots[bot]`; the summary links it. An existing branch is never
  overwritten: the job fails instead.
- **Clean up** with `mode: cleanup`: it deletes the `qa-screenshots/` branches older than `cleanup_older_than_days`
  (`0` = all) and lists what it deleted and kept. It never touches any other branch.

## The callable render (`qa-render.yml`)

`.github/workflows/qa-render.yml` is the render part of the job, callable only (`on: workflow_call`). It renders one
commit of `saltboard/saltboard`, strips the PNG metadata and uploads the PNGs as an artifact of the **calling** run.
It has no publish or cleanup job and no outputs: the caller knows the artifact name, because it passes it in.

| Input | What | Default |
|---|---|---|
| `sha` | The full 40-character commit to render: reachable from a branch or tag of `saltboard/saltboard`, or the current head of one of its open pull requests (below); called from this repository, the calling run's own commit. After checkout `git rev-parse HEAD` must equal it | required |
| `settings` | One JSON object of strings with the keys `screen`, `data_set`, `state`, `app_settings`, `languages`, `system` (the inputs above, same values); a missing key takes its default, an unknown key or a value that is not a string fails | required |
| `artifact_name` | Name of the artifact with the PNGs: letters, digits, `.`, `_`, `-`, at most 100; a failed render also uploads the test reports as `<artifact_name>-reports` | required |
| `retention_days` | Days the artifacts are kept, 1 to 90 | `14` |

A caller in another repository:

```yaml
jobs:
  render:
    permissions:
      contents: read
    uses: saltboard/saltboard/.github/workflows/qa-render.yml@main
    with:
      sha: ${{ needs.resolve.outputs.sha }}
      settings: ${{ needs.resolve.outputs.settings }}
      artifact_name: qa-screenshots-${{ github.run_id }}
```

- **Security.** The job has `contents: read`, gets no secrets, uses no Gradle cache (code from a fork PR could poison
  it) and checks out only `saltboard/saltboard`, by SHA. Inside a called workflow `github.*` is the caller's context,
  so it relies on no event. Inputs reach the shell only through environment variables. The rendered code runs in the
  caller's branch context and could write to that branch's Actions cache whatever the job's permissions. So:
  - in this repository, whose CI and release jobs restore Gradle caches, `sha` must be the commit of the calling run
    (`github.sha`): only the code of the branch the run is on renders, never another branch's or a fork's;
  - a repository that renders code it does not trust (a fork PR) uses no Actions cache in any of its workflows.
- **Which commits.** Before anything of the commit is checked out, the render checks that it belongs to
  `saltboard/saltboard`, so every caller is protected. Forks share its object store, so a commit that GitHub serves
  under its name proves nothing; the render accepts only:
  - a commit reachable from one of its branches or tags (a partial clone of every branch and tag, commits only, is
    searched for it);
  - the current head of one of its open pull requests, fork pull requests included (`refs/pull/<n>/head` is the
    commit, and the REST API says the pull request is open with that head).

  Anything else is refused: a commit that exists only in a fork, an old head of a pull request, the head of a closed
  one. `tools/test-qa-render-commit-check.sh` (run by CI) tests these cases against a throwaway repository.
- **Malformed images.** The metadata filter checks the chunk structure (signature, `IHDR` first, chunk names,
  lengths, CRCs, `IEND`); a broken file fails the run. It runs in the job that ran the rendered code, which can
  change the steps after it, so it is a convenience and not a check a caller can rely on: a caller that publishes the
  artifact validates every file itself.
- **Settings.** Each settings key is passed to the render as the environment variable `QA_SCREENSHOT_<KEY>`
  (`QA_SCREENSHOT_SCREEN`, …), the variables Gradle reads (`qaScreenshotInputs` in `app/build.gradle.kts`).
  `QaWorkflowTest` keeps the keys of `qa-render.yml`, `qaScreenshotInputs`, the render test and the dispatch
  workflow's JSON equal, so a new input cannot be dropped on the way.
- **Older commits.** The contract only grows: new inputs and settings keys are optional, and nothing is renamed or
  removed, neither in the inputs nor in what the render needs from the commit (the `QA_SCREENSHOT_*` variables,
  `-PqaScreenshots`, the `ScreenshotRenderTest` filter, `app/build/qa-screenshots/`). A commit older than a settings
  key does not read it: a non-empty value for such a key refuses the run instead of being ignored, and a commit
  without `qaScreenshotInputs` cannot be rendered at all.

## How it works

`ScreenshotRenderTest` (`app/src/test/kotlin/io/github/saltboard/qa/`) is a JVM test with Robolectric's native
graphics, like the share previews (`code-quality-tooling.md` section 3); it is excluded from the normal unit-test run
and runs with `-PqaScreenshots`. Gradle passes the settings from the `QA_SCREENSHOT_*` environment variables
(`qa-render.yml` sets them) to the test as system properties. The test:

1. parses and checks the inputs (`QaRequest`, `QaAppSettings`, `QaSystemSettings`); a bad input fails before anything
   is rendered;
2. sets the phone's language, layout direction, window, density, theme, font scale, Battery Saver and Reduce
   transparency before the activity starts;
3. builds the app's own `AppContainer` with only what reaches outside the app replaced (`QaContainer`): Garmin by
   `SyntheticGarminRepository` over a `SyntheticAccount`, the key by an in-memory one, the settings by a DataStore of
   their own with the chosen settings written under their real keys, the update checks by ones without network, the
   map by its stand-in (Known limits);
4. draws the whole app as `MainActivity` does (`SaltboardRoot`), on the screen's tab (the `last_tab` setting a cold
   start reads) with a detail screen pushed on top (`SaltboardApp`'s `launchRoute`);
5. lets it load on the test's clock and saves the window as a PNG; `qa-render.yml` then strips its metadata chunks.

So a screenshot is the real app: the real ViewModels, per-card loading, prefetch, theme and navigation.

The render job has no network access to any service of the app: the synthetic repository answers every Garmin request,
the update checks fail at once, and no map tiles are loaded. Screenshots show what a public build shows: the job never
builds with Garmin model names (`app/build.gradle.kts` refuses `-PqaScreenshots` together with
`-PfitProductNames=true`), so the attribution reads "Data from Garmin" without a watch model ([ADR 0003](../../docs/adr/0003-fit-product-names-at-build-time.md)). Never crop the
attribution line out of a screenshot.

## Keeping the job in step with the app

A new or changed screen, app setting or data state works in this job in the same PR (`AGENTS.md`, "Quality"): a
screen option (`QaScreen` and the workflow's `screen` list), an accepted setting key (every key of `AppPreferences` is
accepted on its own) and synthetic data for it (`SyntheticAccount`, a data set or a state). Tests enforce it:

- `QaJobInStepTest` fails when a route of the navigation package has no screen in the job, or when a preference key
  is declared outside `AppPreferences` in a store it does not list with a reason. Routes the job does not render
  are listed there with their reason (the share image, see Known limits; a past day, the filtered activities list
  and one licence's text, [#189](https://github.com/saltboard/saltboard/issues/189)); rendering one removes it from
  that list.
- `QaWorkflowTest` fails when the workflow's screens, data sets or states differ from the render test's, or a
  settings key is missing on the way to the render.

## Known limits

- **Map.** MapLibre Native cannot run on the JVM, so `QaContainer` sets the map engine to its stand-in
  (`architecture.md` §9 "Map"): where an activity's FIT file has a track, the activity detail's map header shows a
  tonal surface of the map's size with the track drawn on it, without a basemap. No tiles are fetched, so the images
  carry no map data; the map credit is drawn over the stand-in as on the phone, so its place and size at every font
  scale and in right to left show in the images. `ActivityDetailMapRenderTest` renders it in every CI run.
- **Share screen** is not a choice yet; its image is rendered by the **Share previews** workflow.
- **Dynamic colour** ("Use wallpaper colors", on by default) uses Robolectric's default system palette; set
  `use_dynamic_color=off` for the app's own colours.
- **Channel badge**: the screens show the DEV badge, as every build that is not a published APK does.
- **One window**: the screenshot is what fits in the window, without scrolling; choose a taller `screen` to see more.
- **Today** is the day of the run, so dates and the parts of today depend on when the job runs (UTC).
- The share choices per sport and the update channel live in stores of their own and are not app settings here.
- Haptics, scrolling feel, real TalkBack and performance stay manual checks on a phone.

## Security

- `workflow_dispatch` only: never on pull requests or pushes; only people with write access can start it.
- `render` calls `qa-render.yml`, which runs the checked-out code with `contents: read`, no secrets, no Gradle cache
  and `persist-credentials: false`.
- `publish` and `cleanup` have `contents: write` and never check out, build or run code. `publish` takes only the
  PNGs of the run's artifact and pushes them without force to a branch that does not exist yet, under
  `qa-screenshots/`. `cleanup` deletes only refs under `refs/heads/qa-screenshots/`.
- Inputs reach the shell only through environment variables; the branch name is checked against a strict pattern.
