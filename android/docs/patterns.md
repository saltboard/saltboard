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
   range also needs its most days in `GarminLimits` and its key prefix in `RANGED_NAMES`, so the cache janitor finds
   its old cuts;
4. an entry in `DayCalls` or `PeriodCalls` when a day or a period reads it: screens and prefetch then ask the same;
5. an answer in `FakeGarminRepository` and `SyntheticGarminRepository` (tests and QA screenshots).
