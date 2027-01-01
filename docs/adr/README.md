# Architecture decision records

Short records of decisions that shape Saltboard and would be expensive to reverse. Each one says what the situation
was, what was decided and what follows from it. A new decision gets the next number; a reversed decision is not
deleted but marked **Superseded by NNNN**.

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-apache-2-0.md) | Licence: Apache-2.0 | Accepted |
| [0002](0002-own-key-personal-api.md) | Each user brings their own Personal API key; no server | Accepted |
| [0003](0003-fit-product-names-at-build-time.md) | Watch model names generated at build time, off in public builds | Accepted |
| [0004](0004-body-composition-trend-gates.md) | Body composition only as a gated trend in kilograms | Accepted |
| [0005](0005-snapshot-windows.md) | Snapshot compares fixed Weeks / Months windows with a baseline | Superseded by [0015](0015-four-tabs.md) |
| [0006](0006-prefetch-rules.md) | Prefetch what the user looks at next; a 429 is the throttle | Superseded by [0016](0016-prefetch-metric-detail-neighbours.md) |
| [0007](0007-no-tracking.md) | No tracking of any kind | Accepted |
| [0008](0008-m3-expressive-translucent-bars-opt-in.md) | Material 3 Expressive; translucent bars are opt-in | Superseded by [0017](0017-translucent-bars-and-smooth-corners-on-by-default.md) |
| [0009](0009-min-sdk.md) | minSdk 31 (Android 12) | Accepted |
| [0010](0010-beta-until-1-0.md) | 0.x is a beta until a community-approved 1.0.0 | Accepted |
| [0011](0011-force-update-and-update-check.md) | Force update from `app-versions.json`; opt-in GitHub update check | Accepted |
| [0012](0012-build-channels.md) | Build channels: stable, nightly, canary, on-demand dev builds; matching update channels | Accepted |
| [0013](0013-auth-failures-routed-once.md) | Auth failures are routed once, by the data layer, to `SessionManager` | Accepted; what stays after a rejected key amended by [0026](0026-joined-sessions-wait-for-their-account.md) |
| [0014](0014-in-app-language-picker.md) | In-app language picker on the platform per-app language (Android 13+) | Accepted |
| [0015](0015-four-tabs.md) | Four tabs; slow signals live on Week, Month and the metric details | Accepted; the four tabs superseded by [0020](0020-one-trends-tab.md), no tab for slow signals by [0021](0021-me-tab.md) |
| [0016](0016-prefetch-metric-detail-neighbours.md) | Prefetch what the user looks at next, a metric detail's neighbouring days included; a 429 is the throttle | Accepted |
| [0017](0017-translucent-bars-and-smooth-corners-on-by-default.md) | Material 3 Expressive; translucent bars and smooth corners are on by default | Accepted; the part on translucent bars superseded by [0019](0019-standard-bars-by-default.md), whose default is superseded by [0023](0023-translucent-bars-by-default.md); the part on smooth corners narrowed by [0024](0024-round-ends-and-smooth-corners.md) |
| [0018](0018-joined-sessions-stay-on-the-phone.md) | Joined sessions, the first data a person creates in the app: ids only, on the phone, kept by "Clear saved data" and "Reset to defaults", deleted on sign-out | Accepted; "deleted on sign-out" amended by [0026](0026-joined-sessions-wait-for-their-account.md): only by "Log out" |
| [0019](0019-standard-bars-by-default.md) | The standard tab bar by default, always in view with whole labels; the translucent look changes only the bars | Accepted; the default superseded by [0023](0023-translucent-bars-by-default.md) |
| [0020](0020-one-trends-tab.md) | One Trends tab for weeks and months | Accepted; the list of tabs superseded by [0021](0021-me-tab.md) |
| [0021](0021-me-tab.md) | A Me tab for the years and the settings; Me loads when it is opened | Accepted |
| [0022](0022-own-profile-picture-from-an-open-host.md) | The own Garmin profile picture, off by default: the one request without a fixed host | Accepted |
| [0023](0023-translucent-bars-by-default.md) | The translucent bars by default; the standard bars as the other choice | Accepted |
| [0024](0024-round-ends-and-smooth-corners.md) | Fully rounded elements always have round ends; smooth corners only for rounded rectangles | Accepted |
| [0025](0025-theme-through-the-system.md) | Theme (System, Light, Dark): one stored choice, handed to the system's night mode of the app | Accepted |
| [0026](0026-joined-sessions-wait-for-their-account.md) | Joined sessions wait up to 30 days for their account after a change of the key | Accepted |

Template: `# NNNN. Title`, then **Status**, **Date** (the day the decision is accepted, `YYYY-MM-DD`, UTC),
**Context**, **Decision**, **Consequences**; at most one screen. A superseded ADR keeps its date; the superseding ADR
has its own.
