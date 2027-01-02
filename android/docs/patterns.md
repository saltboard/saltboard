# Patterns

One way to do what several places need, with a short example. The rules behind them are in
[AGENTS.md](../AGENTS.md) and [architecture.md](architecture.md). Paths are relative to `android/`.

## Tests

What more than one test class sets up is a JUnit rule or a builder in `app/src/test/kotlin/io/github/saltboard/testing/`:

| The test needs | It takes |
|---|---|
| `Dispatchers.Main` (any ViewModel) | `MainDispatcherRule(dispatcher)`: a `StandardTestDispatcher` where the test moves the time, an `UnconfinedTestDispatcher` where work runs at once |
| formats of a locale, nothing drawn | `LocaleRule(Locale.US)` |
| drawn text in the phone's language | `LocaleRule(phone = "en-GB")`; `usePhone(tag)` changes it during the test |
| a test that changes the locale itself, or draws the whole app (`SyntheticApp`) | `LocaleRule()`, which puts it back |
| a shipped language with its resources and direction | `ShippedLanguageRule(language)`, for all of them with `shippedLanguages()` as parameters; `ArabicPhoneRule(region)` for the digits of a region |
| files | JUnit's `TemporaryFolder` |
| the real repository over a fake Garmin | `garminRepository(clock) { request -> request.answer(200, body) }` |
| the real prefetcher in virtual time | `testPrefetcher(target, today)`, with `FakePrefetchGate` and `settle()` |
| a repository, a session, a clock | `FakeGarminRepository`, `FakeSession`, `FakeClock` |

```kotlin
@OptIn(ExperimentalCoroutinesApi::class)
class ActivitiesPagingTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    @get:Rule
    val folder = TemporaryFolder()
}
```

A language that must be set before the activity starts goes around the compose rule:

```kotlin
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)
```

- **End work in `@After`**: it runs before the rules put things back, so scopes and ViewModels (`finish()`) end there
  while the main dispatcher and the folder still exist.
- **The compose rule is the one of `androidx.compose.ui.test.junit4.v2`**. It queues coroutines until the test's clock
  runs them: `waitForIdle`, `runOnIdle` and every search for a node do that, `mainClock.advanceTimeBy` and
  `testing/Settle.kt` do it while `autoAdvance` is off. A check that something does **not** happen comes after one of
  them, or it passes because nothing has run yet. The rule also starts every test in touch mode, where a button takes
  no focus: a test of the keyboard gives it `ComposeUiTestConfig(inputMode = InputMode.Keyboard)` (`ArrangeTodayTest`).
- **`folder.root` exists only once the test runs**: a property that needs it is a getter or `by lazy`.
- **Not**: `Dispatchers.setMain`, `AppLocale.unload` or a temporary folder by hand, a `try`/`finally` that restores the
  locale, a base class where a rule or builder does, the compose rule outside `v2`. `TestSetupRulesTest` finds the calls
  made by hand, the old compose rule and a locale change without its rule, and lists the few exceptions.
- A setup that only one class needs stays in that class.

## A new Garmin request

A request exists only while a screen, a loader or the prefetcher makes it, and its model holds only the fields the app
reads. It needs:

1. the call in `GarminApi` and its shape in `fixtures/personal-api` ([architecture.md](architecture.md) §6);
2. a model in `data/model` (every field nullable with a default) and its case in `ModelParsingTest`;
3. a function in `GarminRepository`, listed in architecture.md §4, and its cache key in `DefaultGarminRepository`. A
   range is a `RangeCall` instead ("The data layer") and a row in `RangeRequestsTest`;
4. an entry in `DayCalls` or `PeriodCalls` when a day or a period reads it: screens and prefetch then ask the same;
5. an answer in `FakeGarminRepository` and `SyntheticGarminRepository` (tests and QA screenshots).

## The data layer

**A range request** is one entry in `RangeCalls` (`data/repository`): the key prefix, how an answer is read, its rows, the
day of a row and the call. The repository cuts the range, caches each part, sorts and clips the rows:

```kotlin
    val hrv = RangeCall<HrvRange, HrvSummary>(
        key = "hrv/range",
        body = HrvRange.serializer(),
        rows = { it.hrvSummaries.orEmpty() },
        dateOf = { it.calendarDate },
        request = { start, end -> hrvDaily(start, end) },
    )
```

```kotlin
    override suspend fun hrvSummaries(range: DateRange, refresh: Boolean) =
        days(RangeCalls.hrv, range, refresh)
```

- `days` keeps one row a day, `rows` every row, `parts` gives the raw answers (weight reads the weigh-in before the
  range from them).
- The entry also goes into `RangeCalls.all`: the cache janitor finds the old cuts of a range there.
- A part has at most 28 days (`BUCKET_DAYS`). An endpoint that takes fewer does not fit.
- **Never change a key** without a reason: it orphans what is on the phone and asks Garmin again. `RangeRequestsTest`
  holds the keys as text.

**A cache file** is replaced in one step with `replaceFile`, so a reader finds the old content or the new one:

```kotlin
replaceFile(cached) { it.writeText(ActivityRuns.encodeCache(runs)) }
```

What a failure means stays with the caller. Not for the user's joined sessions (`OutingStore`) or the profile picture:
where the rename fails, `replaceFile` deletes the old file before it tries again.

**Who may use whom** inside `data`, checked by `ArchitectureRulesTest`:

| Package | Uses |
|---|---|
| `data.model`, `data.error` | of `data` only `data.json` |
| `data.request` (how a request runs: cache only, prefetch, quiet; data age, sync status) | never `data.repository` |
| `data.network` | never `data.repository`; it reads how to run a request from `data.request` |
| `data.repository` | all of them; features talk to it |

## Parts

A **part** is the answer to one request behind a screen: pending (`null`), `Part.Loaded` or `Part.Failed`. A page (a day,
a period, Me) holds its parts in one immutable class with a typed property per part, which implements `PageParts`
(`data/repository/PageParts.kt`):

```kotlin
data class TodayParts(
    val date: LocalDate,
    val hrv: Part<HrvDay?>? = null,
    // …
    override val fetchedAt: Map<DayPart, Long> = emptyMap(),
) : PageParts<TodayParts, DayPart> {
    override fun withAges(ages: Map<DayPart, Long>): TodayParts = copy(fetchedAt = ages)
}
```

| Piece | What it does |
|---|---|
| `PartSlot(key, read, write)` | the place of a part. `merge` is the one rule: a new answer replaces the old one with its age, and a failure never replaces a value |
| `PartRequest` | a slot with the request that fills it. The screen says in `load` what it asks for; `arrive` loads, `peek` reads the cache alone |
| `PartArrival` | an answer on its way: `into(parts)` merges it, `intoGap(parts)` only where the part is still pending (a cache peek), `error` says why it failed |
| `PartLoader` | the parts of all pages in memory: `load` asks Garmin, `peek` fills the gaps from the cache |

- **Typed, not a map from keys to values**: the model builder reads `parts.hrv` with its type, a part of the wrong type
  does not compile, and nothing is cast. The price is one `read` and one `write` per part.
- **Merge into the parts on hand** when the answer arrives, never into those from before the request: other parts have
  arrived since. The ViewModel does it on the main dispatcher.
- **What a write keeps** belongs to the slot: the VO2max of Me keeps the older years it has (`MeRequests.vo2`).
- **An age counts only where it says something about the page**: the period before and the baseline of Trends are closed, so
  their requests bring none (`RequestScope`).
- A page with one such request needs no `PageParts`: the metric detail holds its Day card as one `Part` in its state, merges
  by the same rule and shows it with `cardSection` (`MetricDetailUiState.day`, `daySection`).
- Today and Trends use `PartRequest` (`DayRequest`, `TrendsRequest`) and `PartLoader`. Me has one page and reads the newest
  day the cache has, so its `MeRequest` is a `PartSlot` with its own `load` and `peek`.

**The loader** (`data/repository/PartLoader.kt`) belongs to the ViewModel, which gives it what an empty page is, what to ask
for now and how a page is rebuilt:

```kotlin
    private val parts = PartLoader<DateRange, TrendsParts, TrendsInput>(
        repository,
        empty = { TrendsParts.of(TrendsPeriod.of(it), it) },
        requests = { TrendsRequests.all },
        rebuild = { rebuild(it) },
    )
```

- `load(page, refresh)` launches every request on its own, merges each arrival at once and rebuilds the page. Arrivals during
  a rebuild share the next one, and the last one is on screen when it returns. It gives back the failures by part, in the
  order they arrived; the ViewModel picks those it reports. A lost login cancels the coroutine that called it.
- `peek(page)` says whether the cache filled a gap; the ViewModel then rebuilds the page.
- **No screen flags in it**: when to load, the debounce, `isRefreshing`, which error to report, the neighbours and the
  models in memory (`PageCache`, which calls `forget` for a page it drops) are the ViewModel's. A screen that needs a flag
  here keeps that part to itself.
- **`rebuild` checks `parts[page] !== built`** after it has built off the main thread: a model of older parts is dropped,
  because whoever brought the newer ones rebuilds.

## Shared UI

`core/ui` is split into layers. A package uses itself and those above it in this table, never one below
(`ArchitectureRulesTest`, `UI_LAYERS`; a new package needs a place there):

| Package | Holds |
|---|---|
| `core.ui` | text, formats, units, layout rules, the state of a card (`Section`); nothing drawn |
| `haptics` | what a tap and a swipe feel like, `linkOut` |
| `motion` | springs, "Remove animations" (`rememberAnimatorDurationScale`) |
| `theme` | tokens: colours, topics (`DetailMetric.topic`), type, corners, the names of the shapes, the icons of sports, the line styles of joined sessions |
| `art` | scenes, metric glyphs, sport motifs |
| `translucent` | the translucent bars |
| `components` | cards, tiles, rows, bars, the pager, skeletons, the wrappers of experimental APIs |
| `chart` | charts |
| `map` | the track map |
| `session` | what the activity detail and joined sessions show alike |

- **When something needs a layer below it in the table**, move the one declaration both need up, not the whole file:
  `theme` names a `SaltboardShape`, `components` draws it (`saltboardShape`).
- **In `core/ui`**: what two features use, as a feature never uses another one, and what is a rule of the whole app (a
  token, a format, a wrapper). **In the feature**: everything else, also when a second card of the same feature uses it.
- **Share what is the same, not what looks alike**: a composable that needs a flag per caller stays apart.

**The strong card** of a screen is a `HeroCard`: its colour, corners, the tap and the one sentence for TalkBack. The
content clears the semantics of its texts; a control in it keeps its own stop:

```kotlin
    HeroCard(spoken, open, modifier, tone) {
        Column(Modifier.padding(HeroCardPadding)) {
            Column(Modifier.clearAndSetSemantics {}) {
                WideCardHeader(/* … */ hero = true)
                HeroNumber(number, unit, tone)
            }
            HeroDays(summary, onOpenDay)
        }
    }
```

- The padding is the caller's, because the scene of Today stands outside it.
- `HeroNumber` is for a number with a unit (Me, Trends). The steps of Today have none and count up, so they draw their own.

**A loading card** is a `CardSkeleton` around the card itself with usual values, which gives it the right size at any width,
font and language. Each card keeps its short skeleton next to it: only the label, the tone, the number of lines and the
usual values are in it, and they are what differs.

## A new overview screen with pages

As Trends (`feature/trends`) does it:

1. The parts of a page, a key per part and a `PartRequest` for each ("Parts"), and a builder that turns them into the model
   of the page: pure, with a unit test.
2. The ViewModel: a `PartLoader`, a `PageCache` of models, and one `load(refresh)` that cancels the load before it, peeks,
   waits out a swipe, loads, sets the error and then reads the neighbours from the cache.
3. The state says that the page refreshes (`isRefreshing`) and whether the user asked for it (`isUserRefresh`: a pull, a tap
   on the attribution line, Retry). The user's refresh shows the pull-to-refresh indicator, the app's own the wavy bar.
   A failed refresh goes to `RefreshMessages`, which says each failure once, also over a rotation and a return
   (`OncePerFailure`); the ViewModel sets the error to null when a refresh starts and keeps no "shown" flag.
4. When it asks again and what it prefetches: `AutoRefreshEffect` calls `refreshIfStale`, which does nothing while a load runs
   or the page is fresh. After a load the ViewModel reports the page to a `PrefetchFocusReporter`, as a `PrefetchFocus` whose
   neighbours are in `PrefetchRules` and `PrefetchPlanner` ([architecture.md](architecture.md) §10). What prefetch has
   finished (`completed`) it reads from the cache.
5. The screen in the QA screenshots job ([qa-screenshots.md](qa-screenshots.md)).
6. Its cards: "A new card on an overview screen". Its tests: arrivals and failures from outside (`TrendsArrivalsTest`).

## A new card on an overview screen

With the Body Battery and stress card of Today (`feature/today`) as the example:

1. **Request**: `DayCalls.bodyBattery` in `data/repository/DayCalls.kt`, also in the list `day` (or `context`): a call that
   is in neither is never asked for. Prefetch and the background refresh take it from there. A card that reads parts already
   there needs no new request and no slot. On Trends the request is in `PeriodCalls.kt`, with its lists `compared` and
   `shownOnly`; on Me in `feature/me/MeLoader.kt`. A new Garmin request first needs "A new Garmin request".
2. **Slot**: a key in `DayPart`, a property in `TodayParts` with its line in `part(key)`, and the entry in `TodayRequests`
   (`TodayParts.kt`), which also goes into `all`:

   ```kotlin
       val bodyBattery: DayRequest<BodyBatteryDay?> =
           DayRequest(DayPart.BodyBattery, DayCalls.bodyBattery, { bodyBattery }) {
               copy(bodyBattery = it)
           }
   ```

3. **Model**: a class with what the card shows (`BodyBatteryStressModel`), built from the parts in `TodayModelBuilder`
   (`TodayModel.kt`): pure, with a unit test.
4. **`Section`** (`core/ui/Section.kt`): the builder says `Loading` until every part the card reads has settled, then
   `Shown` with a value, else `Failed` or `Hidden`. Trends names the parts a card waits for in `TrendsSummary.pending` instead.
5. **`cardSection`** (`core/ui/components/CardList.kt`): the card in the list (`changeAndStress` in `TodayDayCards.kt`) with
   its skeleton in the size of the card and Retry. The skeleton also goes into `RowSkeleton` (`TodayCards.kt`), the page
   before any card has arrived.
6. **Arrange Today**: an entry in `TodayCard` (`data/model/TodayArrangement.kt`) at its default place, with an id that never
   changes. The compiler then asks for the requests the card reads (`DayCalls.of`, so a hidden card asks for nothing of its
   own) and its name and badge (`feature/arrange/ArrangeRow.kt`). It does not ask for `CardsWithoutData.kt` (does this watch
   have values for the card?), nor for the id in [qa-screenshots.md](qa-screenshots.md). Trends and Me have a fixed order.
7. **Texts** in every shipped language ([ux-i18n.md](../../docs/ux-i18n.md)). "Data from Garmin" stands once under the title
   of the page, so a card brings none of its own.
8. **QA state**: values for it in `SyntheticAccount` (`app/src/test/kotlin/io/github/saltboard/qa`), then a look at `loaded`,
   `loading` and `failed` ([qa-screenshots.md](qa-screenshots.md)). `TodayQaStatesTest` holds the states of Today.

## A metric's page

The pages of all metrics (`feature/metricdetail`) are one screen: the head, the Day card, the History card and the
explanation. Two frames draw what is the same, rules say what to show, and each kind of metric fills in its own words:

| Piece | File | What it does |
|---|---|---|
| `HeroRow` | `DetailHero.kt` | the head: the glyph, the hero of the kind, Retry of the weigh-in search |
| `DetailHero` | `DetailHero.kt` | value and lines as one live region with one sentence for TalkBack; a button beside it keeps its own stop. Filled with `HeroValue`, `HeroNote`, `HeroUsual` |
| `HistoryFrame` | `HistoryFrame.kt` | the History card: title and dates, range buttons, `switch`, `chart` or `empty`, `stats`, `footer` |
| `dayHero`, `fitnessHero` | `HeroRules.kt` | what the head shows in which state: value, reason for "—", Garmin's word, usual |
| `weightHistory`, `fitnessHistory` | `HistoryRules.kt` | what the cards of Weight, VO2max and fitness age draw |
| `MetricDetailMath`, `MetricEmptyRules`, `RangeFacts` | `MetricDetailModel.kt`, one each | the series, axis and usual band; empty and zero; the facts under the numbers |

A composable asks the rules and writes the words:

```kotlin
    val hero = state.dayHero(LocalUnitSystem.current)
    val gap = hero.gap?.let { heroGapText(it) }
    // …
    DetailHero(spokenList(spoken)) {
        HeroValue(hero.value?.let { formatValue(metric, it) }, unitOf(metric))
        if (gap != null) HeroNote(gap)
    }
```

- **A rule returns a value, an enum or a string resource, never a text**, so a plain unit test holds it (`HeroRulesTest`,
  `HistoryRulesTest`). What every state says and draws is in `MetricHeadStatesTest` and `HistoryCardStatesTest`.
- **`empty` and `stats` are data, the rest are slots**: the frame decides that a history with days that did not load says "not
  loaded" and that the numbers wait for the range. A card that has no numbers without values passes none (VO2max).
- **The value of a day is not one function for all screens**: the history of Body Battery holds the highest level, the head
  of today the present one. `HistoryMappers` reads it for this page only.

**A new metric** with one value a day needs no composable:

1. an entry in `DetailMetric` with its source, chart, threshold and polarity. The compiler then asks for its name
   (`titleRes`), topic, glyph and explanation (`aboutRes`);
2. its value in `HistoryMappers`, and, where it has them, its unit and format (`MetricText.kt`);
3. its place in `MetricEmptyRules` (a counter that may be 0, a night, a "why is it empty" card with its text in
   `whyEmptyRes`), in `usesBaseline` and, with a word of Garmin's, in `qualifierRes`;
4. for a Day card, its request in `MetricDetailViewModel.dayCall` and its chart in `DayCardLoader`;
5. its latest reading in `feature/me/AllMetricsModel.kt` (the list of all metrics gets the row by itself), texts in
   every shipped language, values in `SyntheticAccount` and a look at the QA screen `metric-<metric>`
   ([qa-screenshots.md](qa-screenshots.md)).

A metric that does not fit (several series, its own switch) gets its own card on `HistoryFrame` and its rules in
`HistoryRules.kt`, as Weight does.

## A page of Settings

Settings and every page pushed on it (`feature/settings`, `feature/devoptions`) have one frame, `SaltboardSubPage`
(`core/ui/components`): the collapsing bar with the way back, the insets, the messages and both kinds of bars.
`SubPageColumn` is its scrolling content; the network log puts a lazy list there instead.

```kotlin
    SaltboardSubPage(stringResource(R.string.dev_options_title), onBack) {
        SubPageColumn {
            SegmentedGroup {
                row { shapes -> SwitchListItem(title = R.string.dev_options_switch, /* … */ shapes = shapes) }
                row { shapes -> SwitchListItem(title = R.string.dev_log_extended, /* … */ shapes = shapes) }
                row { shapes -> PageRow(R.string.dev_log_title, R.string.dev_log_open_hint, shapes, onOpenLog) }
            }
        }
    }
```

- **`SegmentedGroup` counts its rows** and gives each one the `shapes` of its place. A row is added where it stands, also
  inside an `if`; no other row changes. The block only collects rows, so texts and `linkOut` are read inside `row { … }`.
- **Rows**: `SwitchListItem` (a setting), `PageRow` (a page of the app), `LinkRow` (leaves the app, with `linkOut`),
  `TextRow` (one statement, `feature/settings`), `QuestionRow` (asks before it removes something, `feature/settings`), `UnitsRow` and its neighbours in `ChoiceRows.kt` (a few named choices).
  Anything else is a `SegmentedListItem` with the `shapes` it gets.
- **What removes something asks first**: one entry in `SettingsQuestion` (title, text, button) and one dialog for all; the
  QA screenshots job has a screen for each (`QaSettingsQuestion`).
- **A link says once that it leaves the app**: a `LinkRow` without a hint has the spoken icon (`OutsideIcon`, "Opens outside
  the app"); with a hint the hint names what opens ("Opens GitHub").
- **Not**: an index or a number of rows in a constant, or a scaffold of its own. `ArchitectureRulesTest` (`ONE_PLACE`)
  finds a collapsing bar of its own (`exitUntilCollapsedScrollBehavior`) and shapes by hand (`segmentedShapes`); any
  other scaffold is for the review to find.

## The share image

What the image shows is decided by plain functions; the composables only draw it (`feature/share`):

| Piece | File | What it does |
|---|---|---|
| `shownTracks` | `ShareModel.kt` | the privacy trim ("Hide start and end"): the only tracks and markers the card gets. The page keeps the result, as it goes through every point |
| `shareCardModel` | `ShareCardModel.kt` | the activity and the choices to a `ShareCardModel`: format, light, scene, metrics, what is named |
| `rememberShareMaps`, `inFormat` | `ShareMaps.kt`, `ShareCardModel.kt` | the map of each format, looked up by what it was taken for (`ShareMapKey`) while composing; until it is there the card waits (`mapWaiting`) and where it fails it shows the route alone |
| `ShareMapSource` | `ShareMapImage.kt` | takes one map with the map engine; a test provides its own (`LocalShareMapSource`) |
| `ShareFrame` | `ShareModel.kt` | the margins of a format, for the card and for the size of its snapshot |
| `ShareCard` | `ShareCard.kt` | draws the model: in the preview, in the file and in the QA renders |

- **A new choice** is a property of `ShareOptions` (or of `ShareUiState`, when it is no choice per sport), one line in
  `shareCardModel` with its case in `ShareCardModelTest`, and its control in `ShareOptionsList`.
- **Never build a `ShareCardModel` by hand**, also not in a preview or a test (`previewModel`): it would show a card the
  app does not make.
- **What the person does** goes to the page as one `ShareActions`, whose defaults do nothing, so a test names only what
  it watches.
