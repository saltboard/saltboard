# 0004. Body composition only as a gated trend in kilograms

**Status:** Accepted

**Date:** 2026-12-10

## Context

Garmin Index scales estimate body fat and muscle by bioimpedance. A single reading can be off by several percentage
points and moves with hydration, meals and exercise; the change over weeks, averaged over several weigh-ins under the
same conditions, tracks far better. Body fat **%** alone misleads: it falls when muscle rises at the same fat. Weight
and body shape are sensitive topics; numbers that swing from day to day invite worry.

## Decision

- Show the latest reading as it is, and a change only when it passes gates: the mean of the **first 3** vs the **last
  3** weigh-ins with body fat, their mean dates **≥ 28 days** apart, an "about the same" band of **±0.5 kg**.
- Tell the change in **kilograms of fat mass and muscle**, not in % points; the chart may stay in %.
- Neutral words (higher / lower / about the same), arrows, **no colour**, no goals, no reference ranges, no BMI, water
  or bone charts. "Show weight" off hides body composition with weight.

## Consequences

- People who weigh in rarely see readings but no change until the gates pass; the card says what is missing ("Needs
  6 weigh-ins with body fat, 4 weeks apart").
- The rules are pure functions with unit tests (`docs/ux-metric-detail.md` "Weight",
  `docs/health.md` §2.2).
