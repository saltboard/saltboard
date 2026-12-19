# Changelog

## 0.1.0-beta.1 (2026-12-19)


### ⚠ BREAKING CHANGES

* **nav:** remove the Snapshot tab ([#140](https://github.com/saltboard/saltboard/issues/140))

### Features

* **activities:** show the rowing split and verify the Robolectric jars ([#261](https://github.com/saltboard/saltboard/issues/261)) ([c86f230](https://github.com/saltboard/saltboard/commit/c86f2306452009cef79045445b51d43b816136cd))
* **activity-detail:** show activity stats before the details download finishes ([#88](https://github.com/saltboard/saltboard/issues/88)) ([c384771](https://github.com/saltboard/saltboard/commit/c3847715eff27e1e965d116b7adf6c05dde1c1dd))
* **chart:** baseline band on the metric detail charts ([#131](https://github.com/saltboard/saltboard/issues/131)) ([24f3b37](https://github.com/saltboard/saltboard/commit/24f3b372232750fc4a7ff06a2547130342d2a899))
* **ci:** render any screen with synthetic data on demand ([#182](https://github.com/saltboard/saltboard/issues/182)) ([6e304e9](https://github.com/saltboard/saltboard/commit/6e304e942cfeb4d29099c8aebe8ab9ee1d703b1c))
* **fitness:** VO2max estimate age and last change in the VO2max detail ([#120](https://github.com/saltboard/saltboard/issues/120)) ([752436c](https://github.com/saltboard/saltboard/commit/752436cdf083808604454616cc7340d8c7ef77ad))
* **i18n:** add European Portuguese overrides and an AI note on Login ([#259](https://github.com/saltboard/saltboard/issues/259)) ([7650786](https://github.com/saltboard/saltboard/commit/7650786d020e43f7db66d3a5c7fd16fd81eb5b37))
* **i18n:** add Indonesian ([#71](https://github.com/saltboard/saltboard/issues/71)) ([70f95df](https://github.com/saltboard/saltboard/commit/70f95dff5a4b938965cfea51ca0ebb2b378db718))
* **i18n:** add Portuguese (Brazil) ([#57](https://github.com/saltboard/saltboard/issues/57)) ([b8f768b](https://github.com/saltboard/saltboard/commit/b8f768b85f093bd608e5a2a5901fc0e1f8d6e6e5))
* **i18n:** say that translations are AI-made and how to report mistakes ([#83](https://github.com/saltboard/saltboard/issues/83)) ([0b0c19b](https://github.com/saltboard/saltboard/commit/0b0c19b7363aba88f0f92dabcc57432756f8ec6e))
* **i18n:** show the AI note in English too ([#156](https://github.com/saltboard/saltboard/issues/156)) ([67eee0e](https://github.com/saltboard/saltboard/commit/67eee0ef403459ad6dd58f34a19540249478a87e))
* **metric:** body composition and the latest weigh-in in the Weight detail ([#129](https://github.com/saltboard/saltboard/issues/129)) ([c76d1fc](https://github.com/saltboard/saltboard/commit/c76d1fc22aa00526f8cd45bb03edb708ed9fd14e))
* **metric:** clearer sleep and weight charts, body water, earlier weigh-in on Week/Month, overnight charge ([#217](https://github.com/saltboard/saltboard/issues/217)) ([e63f5a2](https://github.com/saltboard/saltboard/commit/e63f5a25330ecb521121f5ed28d31fe2e3a3348e))
* **metric:** swipe between days on every metric detail screen ([#216](https://github.com/saltboard/saltboard/issues/216)) ([808967e](https://github.com/saltboard/saltboard/commit/808967eb31c25c3ba02a74a91da973cfed74dc9f))
* **nav:** remove the Snapshot tab ([#140](https://github.com/saltboard/saltboard/issues/140)) ([b057cb5](https://github.com/saltboard/saltboard/commit/b057cb5a0110b0f5568e3b3b23202792ead934c6))
* **qa:** seed, explicit values, scroll positions and three more screens in QA renders ([#256](https://github.com/saltboard/saltboard/issues/256)) ([3e2331b](https://github.com/saltboard/saltboard/commit/3e2331b792ba5c7eacda6e664f30548aceb58f28))
* **settings:** hidden developer options with an in-memory network log ([#248](https://github.com/saltboard/saltboard/issues/248)) ([0d84c12](https://github.com/saltboard/saltboard/commit/0d84c1287ff366e2bdf03eae57911a766ebb93d3))
* **settings:** in-app language picker with an Automatic default ([#92](https://github.com/saltboard/saltboard/issues/92)) ([0b11ada](https://github.com/saltboard/saltboard/commit/0b11adad0fa5f35a46fe709b0328bf9245eddc01))
* **settings:** link the full privacy policy from the Settings privacy text ([#90](https://github.com/saltboard/saltboard/issues/90)) ([107d227](https://github.com/saltboard/saltboard/commit/107d227ad594835bd603fd89b85fcb5c74d7a927))
* **snapshot:** render each Snapshot card as soon as its sources arrive ([#87](https://github.com/saltboard/saltboard/issues/87)) ([6c62cff](https://github.com/saltboard/saltboard/commit/6c62cffffb4152a329ef0a2b5b63494076661bbe))
* **today:** latest weight and fitness on Today every day ([#141](https://github.com/saltboard/saltboard/issues/141)) ([60cb0ce](https://github.com/saltboard/saltboard/commit/60cb0cec40455bbf5493ed662f982fc072ebf8c4))
* **today:** load, refresh and fail each Today card independently ([#85](https://github.com/saltboard/saltboard/issues/85)) ([11eb117](https://github.com/saltboard/saltboard/commit/11eb11765bcbdb8c316a4216838154b8a4e09fd2))
* **trends:** hot-season note on the resting HR and sleep cards ([#127](https://github.com/saltboard/saltboard/issues/127)) ([d76b1ed](https://github.com/saltboard/saltboard/commit/d76b1ed77b4b99f94b6fbd94906b3c641bb78c6e))
* **trends:** HRV status share and sleep regularity on Week and Month ([#124](https://github.com/saltboard/saltboard/issues/124)) ([ca14625](https://github.com/saltboard/saltboard/commit/ca146253d707a2b5a21cad6a3457705980281098))
* **trends:** load Week/Month cards independently and merge refreshes per part ([#89](https://github.com/saltboard/saltboard/issues/89)) ([e48f93c](https://github.com/saltboard/saltboard/commit/e48f93c52db37ef30ef213bf493b47dffe7936b5))
* **ui:** livelier paging, fast edge spring-back on pager and chip rows, stronger tab-bar spring ([#215](https://github.com/saltboard/saltboard/issues/215)) ([7cb25f5](https://github.com/saltboard/saltboard/commit/7cb25f521a4f82ee25d88d4dc88d29481c3358b8))
* **ui:** smooth corners (experimental) for every rounded corner ([#232](https://github.com/saltboard/saltboard/issues/232)) ([d05aaa9](https://github.com/saltboard/saltboard/commit/d05aaa9fa33f9bbfa6b4ec67d91c60da6a48eecd))
* **ui:** springy paging with haptic feedback on every swipeable screen ([#97](https://github.com/saltboard/saltboard/issues/97)) ([a43d939](https://github.com/saltboard/saltboard/commit/a43d9396f2e6cfae61a3ce17b13f9264c8f259af))
* **ui:** springy, overshooting selection highlight in the floating bar ([#96](https://github.com/saltboard/saltboard/issues/96)) ([371ccfa](https://github.com/saltboard/saltboard/commit/371ccfa9309b13e9591b70b92f0fb3429994f0d4))
* **ui:** stronger paging haptics ([#101](https://github.com/saltboard/saltboard/issues/101)) ([6398432](https://github.com/saltboard/saltboard/commit/6398432503f96c0c2592fa6dbb008191ebea1b33))
* **ui:** translucent bars name, per-destination backdrop, visible tab bar shadow ([#230](https://github.com/saltboard/saltboard/issues/230)) ([70ed471](https://github.com/saltboard/saltboard/commit/70ed471faad162408d028d8a9dc4abed0f63abb1))
* **ui:** turn Translucent bars and Smooth corners on by default ([#237](https://github.com/saltboard/saltboard/issues/237)) ([a2ab13f](https://github.com/saltboard/saltboard/commit/a2ab13f983bbf8842b293bc704e4c517c616afbe))


### Bug fixes

* **activities:** group indoor cardio machines with a rower icon and show filtered rows page by page ([#213](https://github.com/saltboard/saltboard/issues/213)) ([8a4477c](https://github.com/saltboard/saltboard/commit/8a4477cb3204a89515d1dc5b9f42a23748f37cad))
* **activity-detail:** cache a details 404 as no details and fill the run and lap charts from the FIT file ([#227](https://github.com/saltboard/saltboard/issues/227)) ([621d982](https://github.com/saltboard/saltboard/commit/621d9821e1fdacfe9cda101e942a4da85ca20ca1))
* **activity-detail:** draw the FIT track when the details have none, no snackbar for a details 404 ([#223](https://github.com/saltboard/saltboard/issues/223)) ([75bb2bd](https://github.com/saltboard/saltboard/commit/75bb2bd100f3dcf4b5c857d47bcb704b522b53d1))
* **art:** redraw the runner and smooth every figure in the Surf art ([#263](https://github.com/saltboard/saltboard/issues/263)) ([0817184](https://github.com/saltboard/saltboard/commit/081718433e4f84e37cd606c59957d3ec9cf5d6d5))
* **coroutines:** rethrow cancellation and inject dispatchers ([#62](https://github.com/saltboard/saltboard/issues/62)) ([f866122](https://github.com/saltboard/saltboard/commit/f86612290b4417a26eb891f52d4004fb36fa4e04))
* **health:** say "too little rest" in the resting heart rate insight ([#150](https://github.com/saltboard/saltboard/issues/150)) ([8b08397](https://github.com/saltboard/saltboard/commit/8b083974838e9a97fac1bcc7ffafe18a6ab07453))
* **i18n:** format activity distances and other numbers with the app locale ([#186](https://github.com/saltboard/saltboard/issues/186)) ([e89bdb3](https://github.com/saltboard/saltboard/commit/e89bdb30025bb9465acfd501f6b0886fa1223194))
* **i18n:** format comparison sizes, zero spoken counts, French spacing, calendar header ([#212](https://github.com/saltboard/saltboard/issues/212)) ([1f532c1](https://github.com/saltboard/saltboard/commit/1f532c1b4be7d613751e9d882acbd9b923d82414))
* **i18n:** numbers through the formatter, Chinese library strings and the map credit ([#250](https://github.com/saltboard/saltboard/issues/250)) ([3237eb3](https://github.com/saltboard/saltboard/commit/3237eb3399d8aaf72e97ed07bb8ebd07c0355a35))
* **i18n:** package Brazilian Portuguese strings ([#166](https://github.com/saltboard/saltboard/issues/166)) ([b4cb101](https://github.com/saltboard/saltboard/commit/b4cb101888790c6706ba77b30df9d57f6a772107))
* **i18n:** translations are AI-made, no native-speaker review step ([#138](https://github.com/saltboard/saltboard/issues/138)) ([4d13bd3](https://github.com/saltboard/saltboard/commit/4d13bd3f7c5f8bd9f8dd5baf160a70188e69ed72))
* **i18n:** typography in the Japanese and French update strings ([#148](https://github.com/saltboard/saltboard/issues/148)) ([d1e1fbc](https://github.com/saltboard/saltboard/commit/d1e1fbc7a97e7f4756e58d4e2a43b5135d15cad7))
* **i18n:** use plurals for counted minutes and days ([#158](https://github.com/saltboard/saltboard/issues/158)) ([197051d](https://github.com/saltboard/saltboard/commit/197051d401b50d76b7f627993d68bef8fdcc6f63))
* **map:** draw a map stand-in without MapLibre in QA renders and tests ([#235](https://github.com/saltboard/saltboard/issues/235)) ([659cf37](https://github.com/saltboard/saltboard/commit/659cf37208299135cb0b3b02afc6d27ef511354e))
* **navigation:** whole tab labels and no-overshoot resize on the floating bar ([#245](https://github.com/saltboard/saltboard/issues/245)) ([1693054](https://github.com/saltboard/saltboard/commit/1693054fde9848a1ab27f2560f29f3ee9b130112))
* **security:** allowlist map requests and cap the FIT download ([#206](https://github.com/saltboard/saltboard/issues/206)) ([996e12c](https://github.com/saltboard/saltboard/commit/996e12c71cfda206beee8df692334a0f6db593f1))
* sleep stage minutes, details notice, LTR licence text and UI test coverage ([#264](https://github.com/saltboard/saltboard/issues/264)) ([05c9404](https://github.com/saltboard/saltboard/commit/05c94045e47dd07c7fd0d8fae87a39e87b7c0a08))
* **snapshot:** always show the latest weigh-in and mark it when out of date ([#72](https://github.com/saltboard/saltboard/issues/72)) ([f540f59](https://github.com/saltboard/saltboard/commit/f540f595b3bb67a32ac2022009f64262294c8fc1))
* **trends:** show failed Week and Month parts as "couldn't load", never as zeros ([#204](https://github.com/saltboard/saltboard/issues/204)) ([49889d7](https://github.com/saltboard/saltboard/commit/49889d7726c183170c1c44a03a4b9b7b0bc64ba8))
* **ui:** keep the Garmin attribution under the title in every screen state ([#255](https://github.com/saltboard/saltboard/issues/255)) ([593b51c](https://github.com/saltboard/saltboard/commit/593b51c2bc39e00e1c1c30dc61a2681210036636))
* **ui:** keep vertical scrolling after a sideways wiggle on swipeable screens ([#197](https://github.com/saltboard/saltboard/issues/197)) ([20722bf](https://github.com/saltboard/saltboard/commit/20722bf5a9dca40a960a0241831281689f86f8f3))
* **ui:** land pager settles exactly on the page at the ends ([#195](https://github.com/saltboard/saltboard/issues/195)) ([974887f](https://github.com/saltboard/saltboard/commit/974887fcef8376e82c02316a6d1b9a01a47f659a))
* **ui:** whole titles at 200 % font and night sky art on the Today Sleep card ([#220](https://github.com/saltboard/saltboard/issues/220)) ([360402b](https://github.com/saltboard/saltboard/commit/360402b4973a3708636ec8863d7cdb769da59dc2))


### Reverts

* restore the floating tab bar from before [#245](https://github.com/saltboard/saltboard/issues/245) ([#254](https://github.com/saltboard/saltboard/issues/254)) ([ed43339](https://github.com/saltboard/saltboard/commit/ed4333996cdc3320cab143fad1c3ac01b5a165cb))

## Changelog

All notable changes to Saltboard are documented in this file. It is maintained by
[release-please](https://github.com/googleapis/release-please) from the Conventional Commit titles of merged
pull requests; each release also gets a short human summary on top (see `.claude/skills/release/SKILL.md`).
Do not edit released sections by hand.

The project follows [Semantic Versioning](https://semver.org/) (while below 1.0, breaking changes bump the
minor version).
