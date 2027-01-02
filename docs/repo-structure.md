# Repository structure

One repository for the app: platform-neutral specs, fixtures and rules at the top, with one issue tracker and one
licence/NOTICE. The Android build lives at the top of its own folder, so Android Studio opens it unchanged. If an
iOS app is started it gets its own `ios/` folder next to it (`docs/ios-plan.md`).

```text
saltboard/
├── README.md, PRIVACY.md, SECURITY.md, CONTRIBUTING.md, CODE_OF_CONDUCT.md, CHANGELOG.md
├── LICENSE                         Apache-2.0
├── NOTICE                          third-party notices
├── AGENTS.md, CLAUDE.md            project rules for people and AI agents (platform-neutral)
├── .claude/
│   ├── agents/                     review panel (product, health, legal, design, security, …)
│   └── skills/                     pr-review, security-audit, licence-audit, release, issue-triage
├── .github/
│   ├── workflows/                  CI, dev build (/build), nightly, canary, release, checks, issue labels,
│   │                               previews, focused tests, QA screenshots (callable render: qa-render.yml),
│   │                               README screenshots
│   └── ISSUE_TEMPLATE/, PULL_REQUEST_TEMPLATE.md, CODEOWNERS, labels.yml, dependabot.yml
├── audits/                         dated AI audit reports (audits/README.md)
├── privacy/                        allowed network hosts, links, dependencies, permissions and manifest components, denied SDKs
├── docs/                           shared specs (platform-neutral): index in docs/README.md; product.md,
│                                   health.md, ux-*.md, setup guides, this file
│   ├── readme/                     the README in the app's other languages
│   ├── screenshots/                the README's screenshots, their render sets and scripts
│   └── adr/                        architecture decision records (NNNN-title.md)
├── fixtures/                       synthetic Personal API responses + FIT generator
├── design/                         icon sources, art generators, the invented town of the README's maps
├── tools/                          generators and repository checks
└── android/                        Gradle root
│   ├── AGENTS.md, CLAUDE.md        Android rules
│   ├── settings.gradle.kts, build.gradle.kts, gradle.properties, gradle/libs.versions.toml, gradle/verification-metadata.xml
│   ├── .editorconfig               ktlint config (docs/code-quality-tooling.md)
│   ├── build-logic/                included build: Gradle task classes and plugins of the app build
│   ├── app/                        the app module; generated art and tables in app/src/generated/kotlin
│   └── docs/                       Android-only docs: architecture.md, patterns.md, design.md (M3E), translucent-bars.md,
│                                   code-quality-tooling.md, qa-screenshots.md, release-signing.md,
│                                   spoken-transcripts.md
```

Rules files: `AGENTS.md` (root, shared rules), `android/AGENTS.md` (Android).
Every agent that reads `AGENTS.md` (Codex, Copilot, Gemini and others) gets them directly; each `CLAUDE.md` is
one line, `@AGENTS.md`, which Claude Code loads as an import (the root file always, a platform file when working
in that folder).

Paths in documents are written relative to the repository root, except inside `android/`, where `app/…` and
`gradle/…` are relative to the Gradle root.
