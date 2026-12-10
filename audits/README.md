# Audits

A dated archive of audits of Saltboard: security, licences, legal, architecture and, later, accessibility and
i18n. Each report is a point-in-time record of one audit at one commit. A report is never edited after merge,
except to fix a link; a newer audit of the same type supersedes it.

Normative rules live in `AGENTS.md` and the specs (`docs/`, `android/docs/`), never in reports. Nothing outside
`audits/` cites a report as a rule.

> **Audits are performed by AI agents and can be wrong.** They are not legal advice and not a professional
> security audit.

## File names

`audits/<type>/YYYY-MM-DD.md`, for example `audits/security/2026-12-15.md`.

- `<type>`: one folder per audit type: `security`, `licences`, `legal`, `architecture`, `accessibility`, `i18n`.
  A folder appears with its first report.
- `YYYY-MM-DD`: the day the audit ran (ISO 8601, UTC).
- A second audit of the same type on the same day gets `-2` (`audits/security/YYYY-MM-DD-2.md`).
- The newest file in a type's folder is the current audit of that type.

## Report template

Every report starts with this header:

```markdown
# <Type> audit, YYYY-MM-DD

- Date: YYYY-MM-DD
- Commit: <full SHA audited>
- Scope: <what was audited, e.g. whole repository>
- Performed by: <AI agent and model name>
- Audit issue: #<n>
- Verdict: <Approve / Approve with notes / Block>

This audit was performed by AI and may contain errors. It is not legal advice or a professional security audit.

## Findings

| ID | Severity | Finding | Issue |
|---|---|---|---|
| F1 | Medium | <one line> | #<n> |

## Notes

Checked and OK: <one line per area>.

Not checked: <area and reason, e.g. "needs CI">.
```

## Process

Every audit follows these steps:

1. An audit issue is opened for the run.
2. The results go to the owner first.
3. Findings that are High/Critical, or that would block publishing the app, are not made public (no public
   issue, comment or file) until the owner has decided and they are fixed or resolved. Security findings go
   through a private GitHub security advisory (`SECURITY.md`).
4. Every other finding becomes its own issue.
5. The report is added as `audits/<type>/YYYY-MM-DD.md` in the pull request that closes the audit issue, with a
   new row in the index below; the summary is also posted as a comment on the audit issue.

## Index

| Date | Type | Verdict | Report |
|---|---|---|---|

No audits yet.
