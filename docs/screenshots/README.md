# README screenshots

The images of the [README](../../README.md) and of its [translations](../readme). They come from the QA screenshots job, which
renders the real app with synthetic data only ([qa-screenshots.md](../../android/docs/qa-screenshots.md)): nothing in them
belongs to a real person, and no image is ever taken on a phone. Every image keeps the line "Data from Garmin".

**The two maps are invented**, and so are the sessions on them: a coastal town that does not exist, a wakesurf session along its
beach and a run around its marina, drawn by the scripts in [design/town](../../design/town/README.md), which also say how to make
them again. Distance, times, pace and speeds follow from the drawn tracks. No map data is in the pictures, so they say
"Fictional map by Saltboard, without any real map data" where the app shows the credit of its real map.
Colours and widths of the drawing follow the map styles that the app uses, OpenFreeMap's `liberty` and `dark`, whose designs and
licences (CC BY 4.0) are in [NOTICE](../../NOTICE).

| Image | Shows |
|---|---|
| `today-light`, `today-dark` | Today at 15:30, with the beach of the Steps card by day |
| `trends-light`, `trends-dark` | Trends, a month with the calendar of the step goal |
| `activities-light`, `activities-dark` | Activities, with a different sport every day |
| `activity-light`, `activity-dark` | The detail of a wakesurf session, with its waves on the map of the invented town |
| `me-light`, `me-dark` | Me, with VO2max over three years |
| `share-image` | The image a shared run becomes (Story, the default style Time of day, at noon), with its route in the invented town; it looks the same in light and dark |

Today, Trends and Activities show the same made-up person, so a day has the same numbers in all three.
**The day** is the third-last one of the month before the run: a run in January 2027 shows 29 December 2026, one in March 2027
shows 26 February 2027. The calendar of Trends is nearly full then, with today's ring and two days to come.
All images are in English, in the app's default look, with metric units and a 24-hour clock, on a phone of 411 × 891 dp. The README
shows the light or the dark image by the reader's theme; a tap on it opens its file here, the light one of a pair, in full size.

## Making them again

After a visible change of these screens, or whenever wanted: **Actions** → **README screenshots** → **Run workflow** on `main`,
or

```sh
gh workflow run readme-screenshots.yml --repo saltboard/saltboard --ref main -f text='Closes #99'
```

**`text`** is optional: one or two sentences that stand under Problem as they are, for example `Closes #99` or `Part of #23`.
It is one paragraph of at most 300 characters that starts with a letter or digit, without a web address or `<`.

The run renders the sets of [sets.json](sets.json) from `main`, converts them (WebP, 720 px wide, at most 120 kB each) and
opens a pull request with old and new next to each other. Like every change ([AGENTS.md](../../AGENTS.md#workflow)), an update
starts as an issue.

- **Only visible changes** are in it: an image whose picture is the same stays, also when another encoder writes other bytes.
  Without any visible change the run opens nothing, and its summary says so. Every run of a month (UTC) shows the same day,
  so its images differ only when the app does; the first run of another month changes the dates and numbers in all of them.
  The pull request names the day.
- **What changed in the app** stands under Problem too: every commit on `main` since the images there were last changed, in
  one folded list for each Conventional Commits type, with a link to the comparison. The titles are inline code, so they
  mention nobody and close no issue. Lists too long for a description keep the newest titles and say how many they leave out.
- **A pull request that is still open** gets the new images as one more commit and a comment that shows them. Its description
  gets the new list and, when the run has one, the new text; everything else in it stays, ticked boxes too. The run never
  forces a push, so commits that a person added stay; when the branch changes while it runs, it stops and says so.

Then, on the pull request:

1. If `text` did not name the issue, name it in the description, with `Closes` or `Part of` before its number.
2. Click **Approve workflows to run**. The checks of a pull request that a workflow opens wait for a person with write access,
   again after every commit of a later run.
3. Look at every image: the right screen, nothing cut off, no placeholder.
4. When an image shows something else than before, change its alternative text in every README
   ([rule](../../CONTRIBUTING.md#readme-and-its-translations)) and the table above, on the same branch.
5. Tick the checklist and approve the pull request: the workflow opened it, so a code owner
   ([CODEOWNERS](../../.github/CODEOWNERS)) can give the review that a merge needs, also the person who started the run.
6. Merge it like any other pull request.

**If the run fails with "the pull request cannot be opened"**, Actions may not open pull requests: an administrator turns on
Settings → Actions → General → Workflow permissions → **Allow GitHub Actions to create and approve pull requests**, and **Re-run
failed jobs** opens it without rendering again. The workflow needs no secret.

A screen is added or replaced in `sets.json`: a name, which is the image's file name, and the inputs in which it differs from
`inputs` (at most nine sets). Whoever removes a set deletes its images too. `time` is set there on purpose: the beach on Today
follows the clock. The date is not: the workflow adds it to every set ([update.py](update.py)).

## How it is safe

The jobs of [readme-screenshots.yml](../../.github/workflows/readme-screenshots.yml) are kept apart: the one that runs the
app's code has a read-only token and is the only one with a cache, that of `main`, which it can only read; a second read-only
one checks, decodes and converts its images as untrusted files ([publish.py](publish.py), [update.py](update.py)), and the
one that can write takes only files with a name of `sets.json`, the listed SHA-256 and the format of a small WebP, without
decoding them. That last job also reads the commit titles, from its own checkout of `main` ([changes.py](changes.py)), so
nothing in the description comes from a job that handled rendered files.
