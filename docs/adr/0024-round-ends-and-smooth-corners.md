# 0024. Fully rounded elements always have round ends; smooth corners only for rounded rectangles

**Status:** Accepted

**Date:** 2026-12-31

## Context

[0017](0017-translucent-bars-and-smooth-corners-on-by-default.md) turned "Smooth corners" on by default for every rounded
corner. On a card the gradual curve looks calm. On a toggle, a long button or a pill label it eases the long sides into
the ends, so the ends look slightly pointed and the middle thick. The floating tab bar was an exception with round ends,
and the other fully rounded elements did not match it (#492).

## Decision

- **The shape decides, not the size.** A corner radius of half the shorter side is a half circle, whatever "Smooth
  corners" says. A smaller radius follows the setting; the smoothing fades out just before the half, so that a radius
  that grows in a morph never jumps.
- A **mixed shape**, such as an option at the end of a toggle, has a half circle outside and its small corners inside.
- An element keeps **one kind of corner** while it is pressed, selected and between those states: the small steps of a
  button or toggle are circular, too.
- The setting keeps its name, its text and its default (on). The rest of 0017 on smooth corners stays in force.

The rule in detail, with the code to use: `android/docs/design.md` §2.3.

## Consequences

- Buttons, toggles, pills and the tab bar look the same with the setting on and off; cards, sheets, dialogs, the map and
  filter chips follow it.
- Buttons and toggles use Material's default shapes. Only the steps that Material takes from the theme's scale are made
  circular, because Material does not morph between a circular and a smooth shape.
- Tests hold the outlines, and a button or toggle with a shape of its own fails the build. A pill with a fixed radius
  just below half its height is for the review to see.
