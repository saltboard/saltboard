<!--
Title = squash-commit message, in Conventional Commits form: type(scope)!: description
e.g. "feat(today): add weight card", "fix(auth): keep the key after a 429".
Never include keys, tokens, real health data, locations or activity ids (also not in screenshots),
or a link to an AI agent session (such as claude.ai/code/session_…), here or in commit messages.

Required sections: Problem, Solution, Tests, Checklist. Optional sections: Diagram, Screenshots, Owner check.
An optional section with nothing to show is deleted, heading included; never write "None" or "n/a" in it.
-->

## Problem

<!-- Required. What is wrong or missing, for whom? Link the issue: "Closes #123". -->

## Solution

<!-- Required. What changes and why this way. Mention new dependencies, network hosts or permissions explicitly. -->

## Diagram

<!-- Optional. A mermaid diagram (in a ```mermaid code block) for non-trivial flows or architecture changes,
e.g. "flowchart LR; Screen --> ViewModel --> Repository --> Cache". Delete this section if there is no diagram. -->

## Tests

<!-- Required. Unit tests added/changed; how you checked it manually (device, Android version, language, font size). -->

## Screenshots

<!-- Optional. UI changes: before/after, light and dark, synthetic data only. Delete this section if the PR does
not change the UI. -->

## Owner check

<!-- Optional. What the owner looks at after merge, one checkbox per check (screen, language, font size,
light/dark), e.g. "- [ ] Trends, week: the sleep card in Arabic at 200 % font". First what a QA render can show (with its
Publish evidence settings), then what needs a phone. In a batch with a QA issue, the open items that QA
evidence does not show move there after merge (AGENTS.md, Workflow). Problems found become new issues that link
this PR. Delete this section if nothing needs a look on a phone. -->

## Checklist

<!-- Required. A ticked box means done; never tick an item that was not done. An item that does not apply to this
PR is not a checkbox (neither ticked nor unticked): move it into a collapsed list under the checklist with a
one-line reason, and set the count in the summary. Before the merge every item is either ticked or in that list.
The pattern:

- [x] PR title follows Conventional Commits
- [x] Tests for new logic or a regression test for the fix

<details><summary>Not applicable (2)</summary>

- New strings / RTL: no strings added or changed
- `NOTICE` and the licence list: no new third-party components

</details>
-->

- [ ] PR title follows Conventional Commits
- [ ] Tests for new logic or a regression test for the fix
- [ ] New strings translated into every shipped language; RTL checked
- [ ] No new network host, permission, tracking/analytics SDK or unreviewed dependency (or explained above)
- [ ] `NOTICE` and the in-app licence list updated for new third-party components
- [ ] Docs updated
