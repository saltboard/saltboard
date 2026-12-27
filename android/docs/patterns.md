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
- **`folder.root` exists only once the test runs**: a property that needs it is a getter or `by lazy`.
- **Not**: `Dispatchers.setMain`, `AppLocale.unload` or a temporary folder by hand, a `try`/`finally` that restores the
  locale, a base class where a rule or builder does. `TestSetupRulesTest` finds the calls made by hand and a locale
  change without its rule, and lists the few exceptions.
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
