# CI caches

## Summary

**What a cache is for.** A build can need close to 1 GB of downloads and has a lot to compile. GitHub Actions can keep these
files between runs, in a cache. A build with a cache is faster and does not ask Maven Central for everything again.

**The one danger.** A run unpacks a cache before it builds, and Gradle uses much of it without another check. If somebody
can put a bad file into the cache of `main`, later builds of `main` and of every pull request use it.

**The one rule.** Only code that is on `main` writes the cache of `main`. Code of a pull request may read it. A build
signed with the release key uses no cache at all.

| Workflow: jobs | Whose code it runs | Cache | Why |
|---|---|---|---|
| `ci.yml`: `lint`, `tests` | the pull request's, or that of `main` | **write** on `main` (`tests`: only part 1), read on a pull request | These two keep the cache fresh for all others |
| `ci.yml`: `build` | the pull request's, or that of `main` | **read** | An entry of its own would only take space |
| `ci.yml`: `verification` | the pull request's | **none** | It writes the checksums, so every file must be a fresh download |
| `rtl-previews.yml`: `render` | the pull request's, or that of the chosen branch | **write** on `main`, read elsewhere | An entry with what this render needs |
| `focused-tests.yml`: `tests` | that of the chosen branch | **read** | A quick check; it has nothing to add |
| `dev-build.yml`: `build` | **a pull request's, in a run on `main`** | **read** | Its run could write the cache of `main`, so GitHub must refuse it |
| `qa-screenshots.yml`: `render` | that of the chosen branch or tag | **read** (none in a fork) | It calls `qa-render.yml`, job `render-cached` |
| `readme-screenshots.yml`: `render` | that of `main` | **read** (none in a fork) | It calls `qa-render.yml`, job `render-cached` |
| `qa-render.yml`: `render-cached` | that of the branch of the run | **read** | Renders of this repository |
| `qa-render.yml`: `render` | **any branch's or pull request's, forks included** | **none** | Renders for the QA media repository, and in forks |
| `canary.yml`: `canary` | that of `main` | **none** | Signed with the release key |
| `nightly.yml`: `nightly` | that of `main` | **none** | Signed with the release key |
| `release.yml`: `apk` | that of the release tag | **none** | Signed with the release key |
| `dev-build-sign.yml`: `sign` | none: it signs a finished APK | **none** | Holds the dev key |

"Write" includes reading. A job that is not in the table does not build the app and has no step that uses a cache the check knows.

## How it works

### Every branch has its own cache

- A run saves only for the branch, or the pull request, that it runs on.
- A run can read the cache of its own branch and that of `main`.
- A run on `main` never reads what another branch or a pull request saved.

So a normal pull request run cannot harm `main`, even if the pull request changes the workflow file: whatever it saves
stays with that pull request.

### Cache poisoning

Poisoning means: somebody saves a bad cache, and a later build trusts it. Here that needs a run that has both:

1. it runs **on `main`**, so what it saves belongs to `main`, and
2. it runs **code of a pull request**, which nobody has merged.

`dev-build.yml` is such a run. A `/build` comment starts it on `main`, and it builds the commit of the pull request. That
is why it can only read. In the QA media repository, **Publish evidence** is such a run too, and it has no cache.

These triggers also start a run on `main`: `issue_comment`, `issues`, `workflow_run`, `schedule` and
`pull_request_target`. The workflows here that use one of the first four run no code of a pull request, and none uses
`pull_request_target`.

### Why reading is safe

- **Nothing secret is in the cache.** It holds public downloads and results of building public code. No job that writes it
  has a secret.
- **Only `main` can change it.** A pull request that reads the cache can spoil only its own run.
- **Downloads are checked again.** Gradle compares every dependency with its checksum
  ([CONTRIBUTING.md](../CONTRIBUTING.md#dependency-verification)).

Gradle's build cache, its transformed files and its generated jars have **no checksum**. They are safe only because
nothing but code of `main` writes them. This is why the one rule matters.

### Why builds signed with the release key use none

People install these builds, and a phone accepts them as an update. So such a build takes nothing from an earlier run, not
even from one on `main`. If the cache were ever bad, the released app would not be affected. The price is a slower build.

**A dev build may read the cache**, although its APK is signed too, with the dev key:

- it runs code that is not merged anyway, so the cache of `main` is the safer part of it;
- the job that builds has no secret and cannot save a cache. Another job, without a cache, signs the APK;
- it can never update the released app: it has another key, and the signing job accepts only the package of "Saltboard Dev".

### Renders and the QA media repository

- **README screenshots and QA screenshots** run in this repository and read the cache of `main`. They take the entry of the
  `tests` job, because only that one has everything a render needs.
- **The QA media repository** (`saltboard/saltboard-qa-media`) renders pull requests, also from forks, with
  `qa-render.yml` of this repository. A cache belongs to one repository, so it cannot reach ours. It uses none of its own
  either: its downloads come from a **dependency store**, an artifact that a run on its `main` makes and every render
  checks. How that works:
  [qa-screenshots.md](../android/docs/qa-screenshots.md#dependency-store). Its own check, "No Actions cache", refuses a
  cache in its workflows. It calls `qa-render.yml` at `main`, so a change here reaches it at once.

## What protects each rule

| Rule | Protected by |
|---|---|
| A branch cannot write the cache of `main` | GitHub |
| Dev builds, focused tests, QA renders, README renders and the `build` job of `ci.yml` save nothing | GitHub, through `cache-mode: read` or `none`, whatever the code in the job does |
| A job that checks out another commit has `read` or `none` | `tools/check-workflow-caches.py` |
| A workflow with a secret or an environment has `none` in every job, and no step asks for a cache | `tools/check-workflow-caches.py`; GitHub enforces the `none` |
| The table above matches the workflows | `tools/check-workflow-caches.py` |
| A changed download is refused | Gradle's dependency verification |

`tools/check-workflow-caches.py` runs in CI, in "Repository checks". It cannot see everything. **Only the review protects**
these points (the `security-audit` skill, section 2.10, has the rule and what to look for):

- code of a pull request that comes in another way than `actions/checkout`: `git fetch`, a script, an artifact, or an
  action or workflow of another repository;
- an action that uses the cache and that the check does not know;
- a new trigger that starts a run on `main`;
- `cache-read-only` in the jobs `lint` and `tests` of `ci.yml`, which save on `main` only. It is a request to
  `setup-gradle`, not a lock: these jobs have no `cache-mode`, so their code could still save for its own branch. That is
  fine only while they run no other code than that of their branch;
- the condition behind "write on `main`": the check compares only the first word of the cell;
- the check itself: a pull request runs its own version of it;
- everything that is merged: from then on it is code of `main` and may write the cache.

## When the cache renews and goes away

- **A merge to `main`** starts CI, which saves new entries. An entry is never changed; the next run takes the newest one.
  When merges come quickly, GitHub can skip a waiting run, and the next one saves instead.
- **Build results** do not pile up: a job that saves on `main` starts with an empty build cache, so an entry holds
  those of one run.
- **A changed dependency** does not empty the cache. Gradle downloads only the files that are missing, and the next entry
  from `main` has them.
- **GitHub removes** entries that nobody used for some time and, when the repository is over its limit, the oldest ones.
  The numbers are in
  [GitHub's documentation](https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching).
  Entries of other branches count towards the same limit, so they can push out those of `main`. That costs time, not
  safety.
- **An empty cache** is safe. The run downloads and compiles everything, so it is slower. Maven Central can refuse
  that many downloads (HTTP 429), and then the run fails: start it again later. The next CI run on `main` fills the cache.
- **If an entry looks wrong**, delete all entries (**Actions → Caches**, or `gh cache delete --all`) and let CI run on
  `main`.

## How to change something

**Add a workflow or a job that builds:**

1. Ask whose code it runs, and on which branch the run is.
2. Choose the least that works. A new job that reads or writes the cache needs the owner's agreement in the issue, like
   any loosened setting (below). A secret or an environment in the workflow: `cache-mode: none` for the whole workflow, and
   `cache-disabled: true` for `setup-gradle`. Another commit than the run's own: `cache-mode: read` or `none`. Anything
   else: `cache-mode: read` and `cache-read-only: true`.
3. Let it write only if it runs on `main`, runs only code of `main` and saves something the others need. Then set
   `cache-cleanup: never` too ([why](../CONTRIBUTING.md#dependency-verification)).
4. Add its row to the table. The first word in the "Cache" column is **none**, **read** or **write**.
5. Run `tools/check-workflow-caches.py`.

**Make a setting stricter:** change it and update this page.

**Loosen a setting** (a job may do more after the change than before): describe the change in an issue first. The owner has
to agree to it there, in words; a label is not enough. Update this page in the same pull request. Without both, the review
blocks the merge.

`cache-mode` takes no expression, so one job cannot switch between `read` and `none`. A job with `none` cannot call a
workflow that has a job with `read`; GitHub does not start such a run.

## What is not tested here

These points are known behaviour of GitHub or of `setup-gradle`. The project relies on them and has not tested them:

- the caches of branches, pull requests and repositories are kept apart as described above;
- which triggers start a run on `main`;
- a job with `cache-mode: read` cannot save, and one with `none` can neither read nor save, even when its code tries to
  ([GitHub's description](https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching#controlling-cache-access-with-cache-mode));
- `setup-gradle` only reads on other branches than `main` when no input says otherwise (`rtl-previews.yml`);
- when GitHub removes entries, and that it can skip a waiting run.

One point was seen in a run: GitHub refused to start
[a workflow with `cache-mode: none`](https://github.com/saltboard/saltboard/actions/runs/52834675211) that calls one with a
`read` job.
