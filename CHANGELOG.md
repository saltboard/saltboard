# Changelog

## 0.1.0-beta.1 (2026-12-12)


### ⚠ BREAKING CHANGES

* **nav:** remove the Snapshot tab ([#140](https://github.com/saltboard/saltboard/issues/140))

### Features

* **activity-detail:** show activity stats before the details download finishes ([#88](https://github.com/saltboard/saltboard/issues/88)) ([c384771](https://github.com/saltboard/saltboard/commit/c3847715eff27e1e965d116b7adf6c05dde1c1dd))
* **chart:** baseline band on the metric detail charts ([#131](https://github.com/saltboard/saltboard/issues/131)) ([24f3b37](https://github.com/saltboard/saltboard/commit/24f3b372232750fc4a7ff06a2547130342d2a899))
* **fitness:** VO2max estimate age and last change in the VO2max detail ([#120](https://github.com/saltboard/saltboard/issues/120)) ([752436c](https://github.com/saltboard/saltboard/commit/752436cdf083808604454616cc7340d8c7ef77ad))
* **i18n:** add Indonesian ([#71](https://github.com/saltboard/saltboard/issues/71)) ([70f95df](https://github.com/saltboard/saltboard/commit/70f95dff5a4b938965cfea51ca0ebb2b378db718))
* **i18n:** add Portuguese (Brazil) ([#57](https://github.com/saltboard/saltboard/issues/57)) ([b8f768b](https://github.com/saltboard/saltboard/commit/b8f768b85f093bd608e5a2a5901fc0e1f8d6e6e5))
* **i18n:** say that translations are AI-made and how to report mistakes ([#83](https://github.com/saltboard/saltboard/issues/83)) ([0b0c19b](https://github.com/saltboard/saltboard/commit/0b0c19b7363aba88f0f92dabcc57432756f8ec6e))
* **metric:** body composition and the latest weigh-in in the Weight detail ([#129](https://github.com/saltboard/saltboard/issues/129)) ([c76d1fc](https://github.com/saltboard/saltboard/commit/c76d1fc22aa00526f8cd45bb03edb708ed9fd14e))
* **nav:** remove the Snapshot tab ([#140](https://github.com/saltboard/saltboard/issues/140)) ([b057cb5](https://github.com/saltboard/saltboard/commit/b057cb5a0110b0f5568e3b3b23202792ead934c6))
* **settings:** in-app language picker with an Automatic default ([#92](https://github.com/saltboard/saltboard/issues/92)) ([0b11ada](https://github.com/saltboard/saltboard/commit/0b11adad0fa5f35a46fe709b0328bf9245eddc01))
* **settings:** link the full privacy policy from the Settings privacy text ([#90](https://github.com/saltboard/saltboard/issues/90)) ([107d227](https://github.com/saltboard/saltboard/commit/107d227ad594835bd603fd89b85fcb5c74d7a927))
* **snapshot:** render each Snapshot card as soon as its sources arrive ([#87](https://github.com/saltboard/saltboard/issues/87)) ([6c62cff](https://github.com/saltboard/saltboard/commit/6c62cffffb4152a329ef0a2b5b63494076661bbe))
* **today:** latest weight and fitness on Today every day ([#141](https://github.com/saltboard/saltboard/issues/141)) ([60cb0ce](https://github.com/saltboard/saltboard/commit/60cb0cec40455bbf5493ed662f982fc072ebf8c4))
* **today:** load, refresh and fail each Today card independently ([#85](https://github.com/saltboard/saltboard/issues/85)) ([11eb117](https://github.com/saltboard/saltboard/commit/11eb11765bcbdb8c316a4216838154b8a4e09fd2))
* **trends:** hot-season note on the resting HR and sleep cards ([#127](https://github.com/saltboard/saltboard/issues/127)) ([d76b1ed](https://github.com/saltboard/saltboard/commit/d76b1ed77b4b99f94b6fbd94906b3c641bb78c6e))
* **trends:** HRV status share and sleep regularity on Week and Month ([#124](https://github.com/saltboard/saltboard/issues/124)) ([ca14625](https://github.com/saltboard/saltboard/commit/ca146253d707a2b5a21cad6a3457705980281098))
* **trends:** load Week/Month cards independently and merge refreshes per part ([#89](https://github.com/saltboard/saltboard/issues/89)) ([e48f93c](https://github.com/saltboard/saltboard/commit/e48f93c52db37ef30ef213bf493b47dffe7936b5))
* **ui:** springy paging with haptic feedback on every swipeable screen ([#97](https://github.com/saltboard/saltboard/issues/97)) ([a43d939](https://github.com/saltboard/saltboard/commit/a43d9396f2e6cfae61a3ce17b13f9264c8f259af))
* **ui:** springy, overshooting selection highlight in the floating bar ([#96](https://github.com/saltboard/saltboard/issues/96)) ([371ccfa](https://github.com/saltboard/saltboard/commit/371ccfa9309b13e9591b70b92f0fb3429994f0d4))
* **ui:** stronger paging haptics ([#101](https://github.com/saltboard/saltboard/issues/101)) ([6398432](https://github.com/saltboard/saltboard/commit/6398432503f96c0c2592fa6dbb008191ebea1b33))


### Bug fixes

* **coroutines:** rethrow cancellation and inject dispatchers ([#62](https://github.com/saltboard/saltboard/issues/62)) ([f866122](https://github.com/saltboard/saltboard/commit/f86612290b4417a26eb891f52d4004fb36fa4e04))
* **i18n:** translations are AI-made, no native-speaker review step ([#138](https://github.com/saltboard/saltboard/issues/138)) ([4d13bd3](https://github.com/saltboard/saltboard/commit/4d13bd3f7c5f8bd9f8dd5baf160a70188e69ed72))
* **snapshot:** always show the latest weigh-in and mark it when out of date ([#72](https://github.com/saltboard/saltboard/issues/72)) ([f540f59](https://github.com/saltboard/saltboard/commit/f540f595b3bb67a32ac2022009f64262294c8fc1))

## Changelog

All notable changes to Saltboard are documented in this file. It is maintained by
[release-please](https://github.com/googleapis/release-please) from the Conventional Commit titles of merged
pull requests; each release also gets a short human summary on top (see `.claude/skills/release/SKILL.md`).
Do not edit released sections by hand.

The project follows [Semantic Versioning](https://semver.org/) (while below 1.0, breaking changes bump the
minor version).
