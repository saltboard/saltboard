<!--
Title = squash-commit message, in Conventional Commits form: type(scope)!: description
e.g. "feat(snapshot): add weight card", "fix(auth): keep the key after a 429".
Never include keys, tokens, real health data, locations or activity ids (also not in screenshots),
nor a link to an AI agent session (such as claude.ai/code/session_…), here or in commit messages.
-->

## Problem

<!-- What is wrong or missing, for whom? Link the issue: "Closes #123". -->

## Solution

<!-- What changes and why this way. Mention new dependencies, network hosts or permissions explicitly. -->

## Diagram (optional)

<!-- A mermaid diagram (in a ```mermaid code block) for non-trivial flows or architecture changes,
e.g. "flowchart LR; Screen --> ViewModel --> Repository --> Cache". Delete this section if not needed. -->

## Tests

<!-- Unit tests added/changed; how you checked it manually (device, Android version, language, font size). -->

## Screenshots

<!-- UI changes: before/after, light and dark, synthetic data only. Delete if not a UI change. -->

## Owner check (optional)

<!-- What the owner looks at on a phone after merge, one checkbox per check (screen, language, font size,
light/dark), e.g. "- [ ] Week: the sleep card in Arabic at 200 % font". Problems found become new issues that
link this PR. Delete if nothing needs a look on a phone. -->

## Checklist

- [ ] PR title follows Conventional Commits
- [ ] Tests for new logic or a regression test for the fix
- [ ] New strings translated into every shipped language; RTL checked
- [ ] No new network host, permission, tracking/analytics SDK or unreviewed dependency (or explained above)
- [ ] `NOTICE` and the in-app licence list updated for new third-party components
- [ ] Docs updated
