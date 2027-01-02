# Spoken transcripts

What TalkBack reads on every screen is written down in [`app/src/test/spoken/`](../app/src/test/spoken), one English
text file per screen and state, and checked in CI. A change of what is heard is then a line in the diff of a pull
request, like a changed picture. Rules hold for every stop, in every shipped language.

```text
Selected, Lap 2
    checkbox | double tap: Show the whole activity
```

The first line is what is heard at a stop, the state first. The second one is the rest that TalkBack gets: the role,
the place in a row of choices, what a double tap or a long press does where the app names it, the actions of TalkBack's
menu, and whether a change is announced. `not heard` and `not in its menu` mark what the app gives and nobody hears.

After a step (`== Double tap on “Lap 2” ==`) the file says what is heard, where the focus is and which stops are new or
changed (`+`).

## Updating them

`SpokenTranscriptsTest` fails when a file is missing or differs. With Gradle, write all files again and look at the
diff:

```sh
gradle :app:testDebugUnitTest --tests '*SpokenTranscripts*' -Pcoverage=false -PwriteSpokenTranscripts
```

Without it, take the text from the log of the failed CI job, where it stands whole between `=====BEGIN today.txt` and
`=====END today.txt`, and take the four spaces off that Gradle puts before each line. The
[Focused tests](../../CONTRIBUTING.md#focused-tests) workflow with `SpokenTranscripts*Test` gives it in three minutes.

Read the new lines before committing them: they are what a person hears.

- **A new screen of the QA job** needs a `SpokenCase` in `SpokenCases`, or a reason for none in `SpokenCases.WITHOUT`
  (`SpokenCasesTest`). The screens, states and data are those of [the QA job](qa-screenshots.md), on a fixed day.
- **A new state** gets a transcript when something else is read in it, not for every combination.
- **A step** is a `Tap`: a double tap on a stop, or one of its actions. It goes through the same nodes as TalkBack.

## Rules

`SpokenRules` holds for every screen of a transcript and, in `SpokenLanguagesTest`, for the screens with the most values in every shipped
language, without files: no sign that is read as a word ("·", "≈", "/"), no dash for "to", no abbreviation and no unit
as a symbol where there are whole words, no name that a voice reads wrong, nothing twice in one stop, no control
without a name, no stop without anything to say, no description that is not heard, no action that no menu lists, and no
new name of the tapped button before the news.

`SpokenExceptions` lists what breaks a rule, by design or until an issue is solved, each with its reason. When the
fault is gone, its exception fails until it is taken out.

The percent sign is allowed: voices read it as the word.

## What the model is built on

The test turns a screen reader on and reads the `AccessibilityNodeInfo` of each node, the events and the announcements
that the app gives to Android (`ReaderTree`). How TalkBack makes speech of them is a model (`SpokenScreen`,
`SpokenChange`). These parts of it agree with what was heard on a phone, in English:

| Heard | So the model |
|---|---|
| "Selected, Time of day", although the description is "Time of day: daylight" (#543) | reads the state first, and the written text of a node before its description |
| "Average pace, 8:20 per kilometer, average heart rate, 153 beats per minute" | reads a card as one stop, and a description where there is no written text |
| "Offline · showing saved data", with the dot as a word (#540) | writes texts down as they are, and has a rule for signs |
| After a tap on the arrow to the day before: its new name, then the title (#541) | reads the focused stop before the live regions |
| "Selected" once for a chosen lap | reads a new state alone |

These parts follow from the nodes and were not compared with a phone:

- the order of the stops: each node names the one that it comes before;
- parts of a stop that are stops themselves, such as a button in a card, are not read with it;
- "Checked" and "Not checked" for a checkbox without a state of its own;
- a live region says all its texts but those of its buttons;
- of several live regions and messages after one step, which comes first.

## Limits

- **How it sounds**: how a voice pronounces a word, number or sign, and its pauses.
- **TalkBack itself**: its words for roles, hints and places, which also depend on its version and settings, and other
  screen readers.
- **Gestures and the real focus**: where the focus goes when a window opens, and scrolling to what is off the screen. The
  window of a test is as high as the page, or shows the start of a long list. What a side of the window cuts off in a
  row that scrolls is written down as Android gets it, which can be without a name.
- **Short-lived texts**: a screen is read once it is still, so what comes and goes in between is missing, apart from
  one-off messages.
- **Maps**: the tests draw a stand-in for the map, and its credit.

These still need a phone.
