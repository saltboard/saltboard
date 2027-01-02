# Documentation

Shared, platform-neutral specs live here; Android-only docs are in `android/docs/`. Paths are relative to the
repository root.

## Product and rules

| Doc | What |
|---|---|
| [glossary.md](glossary.md) | Terms: stable, nightly, canary, dev build, update channel, force update, SemVer, … |
| [product.md](product.md) | Vision, principles, screens, metrics and data mapping |
| [health.md](health.md) | Health and metric rules: baselines, thresholds, wording, insights |
| [ios-plan.md](ios-plan.md) | If we build an iOS app: feature rules, shared logic, CI, versioning |
| [adr/](adr/README.md) | Architecture decision records: the "why" behind the big choices |
| [design-review/2026-12-redesign.md](design-review/2026-12-redesign.md) | The redesign of December 2026: the direction, rules, objections and answers, mockups |
| [app-versions.md](app-versions.md) | `app-versions.json`: the force-update file (minimum / recommended version, update pages) |

## UX specs (current behaviour, per screen)

| Doc | Screen or feature |
|---|---|
| [ux-home.md](ux-home.md) | Today |
| [ux-trends.md](ux-trends.md) | Trends: the cards of a week and of a month |
| [ux-me.md](ux-me.md) | Me: VO2max over the years, the last weeks, the own months, the first weeks, all metrics |
| [ux-period-navigation.md](ux-period-navigation.md) | Top bar, swipe, pickers, relaunch, weeks and months (Today, Trends) |
| [ux-empty-states.md](ux-empty-states.md) | Empty, zero and not-synced states |
| [ux-metric-detail.md](ux-metric-detail.md) | Metric detail screen, including the latest weigh-in and body composition |
| [ux-fitness-metrics.md](ux-fitness-metrics.md) | VO2max and fitness age |
| [ux-sleep-coach.md](ux-sleep-coach.md) | Garmin Sleep Coach card |
| [ux-activities.md](ux-activities.md) | The activity list: rows, months, chips, sports that are over, totals |
| [ux-activity-extras.md](ux-activity-extras.md) | Activity detail: sweat loss, laps, share image, charts, HR zones, calories, wakesurf runs |
| [ux-art.md](ux-art.md) | Illustrations: background art, Login, local scenes |
| [ux-units.md](ux-units.md) | Metric / imperial units and 12/24-hour time |
| [ux-i18n.md](ux-i18n.md) | Languages, RTL, formatting |
| [developer-options.md](developer-options.md) | How-to for people: the hidden developer options and the network log |

## Android

| Doc | What |
|---|---|
| [architecture.md](../android/docs/architecture.md) | Stack, packages, data flow, cache, prefetch and data loading |
| [patterns.md](../android/docs/patterns.md) | One way to do what several places need, with examples: tests, a Garmin request, the data layer, the parts of a screen, a new card |
| [design.md](../android/docs/design.md) | Design system: Material 3 Expressive tokens, components, verified M3E APIs |
| [translucent-bars.md](../android/docs/translucent-bars.md) | The translucent bars, the default look of the bars (experimental) |
| [code-quality-tooling.md](../android/docs/code-quality-tooling.md) | ktlint, Kover, rendering the app in tests |
| [qa-screenshots.md](../android/docs/qa-screenshots.md) | The QA screenshots workflow: any screen with synthetic data, state and settings; its callable render and destinations |
| [spoken-transcripts.md](../android/docs/spoken-transcripts.md) | What TalkBack reads on every screen, written down and checked in CI |
| [release-signing.md](../android/docs/release-signing.md) | Release key, secrets, rotation |

## Repository

| Doc | What |
|---|---|
| [repo-structure.md](repo-structure.md) | Layout of the repository |
| [ci-cache.md](ci-cache.md) | The CI caches: which workflow may write, read or not use them, why, and how to change that |
| [public-repo-setup.md](public-repo-setup.md) | One-time setup of the public repository (maintainers) |
| [../PRIVACY.md](../PRIVACY.md), [../SECURITY.md](../SECURITY.md) | Privacy and security model, vulnerability reports |
| [readme/](readme) | The README's part for people who use the app, in every shipped language ([rule](../CONTRIBUTING.md#readme-and-its-translations)) |
| [screenshots/](screenshots/README.md) | The README's screenshots and how to make them again |
| [../CONTRIBUTING.md](../CONTRIBUTING.md) | How to contribute, checks, versioning |
| [../audits/](../audits/README.md) | Dated archive of AI audit reports (security, licences, legal) |

Design sources and generators: `design/` (each folder has a README); repository checks and generators: `tools/`.
