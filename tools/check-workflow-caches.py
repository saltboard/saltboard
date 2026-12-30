#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

"""Checks which jobs of the workflows use the shared Actions cache (docs/ci-cache.md).

 1. Signed builds start from scratch: when a job of a workflow has an `environment` or a secret, every job of that
    workflow has `cache-mode: none`, so that a job which signs or publishes gets nothing from a job with a cache. No
    step of them, local composite actions included, uses a cache action or a cache input known here; any other one
    gets no cache from GitHub either.
 2. The cache of a branch holds only what the code of that branch wrote: a job that checks out another commit than
    the one its run is on (`ref` or `repository` of actions/checkout) has `cache-mode: read` or `none`.
 3. A job with `cache-mode: none` calls only workflows of this repository whose jobs all have `none`: GitHub refuses to
    start the run when one of them has `read`, even if that job would be skipped. The check is stricter than that: it
    also reports a called job without the key.
 4. Every `cache-mode` has a known value (actionlint does not know the key: .github/actionlint.yaml).
 5. The table in docs/ci-cache.md names every job with a step that can use a cache (setup-gradle in every build), or that
    calls a workflow with one, and gives what the job may do: write, read or none.

GitHub enforces `cache-mode` through the job's cache token, whatever runs in the job:
https://docs.github.com/en/actions/reference/workflows-and-actions/dependency-caching#controlling-cache-access-with-cache-mode
Rule 2 does not see a commit that a script fetches itself (`git fetch`) or that an action or a reusable workflow of
another repository checks out.

Needs PyYAML. Usage: tools/check-workflow-caches.py [<repository root>]
"""

import pathlib
import re
import sys

import yaml

DOC = "docs/ci-cache.md"
# What a job may do with the cache, from the least to the most.
LEVELS = ("none", "read", "write")
MODES = ("read", "write", "write-only", "none")
# The input that switches off the cache of an action that otherwise uses one.
CACHE_OFF = {
    "gradle/actions/setup-gradle": ("cache-disabled", "true"),
    "gradle/actions/dependency-submission": ("cache-disabled", "true"),
    "actions/setup-go": ("cache", "false"),
    "actions/setup-node": ("package-manager-cache", "false"),
}
# The secrets context in an expression: secrets.NAME, secrets['NAME'], toJSON(secrets). GitHub ignores the case.
SECRET = re.compile(r"\$\{\{(?:'[^']*'|(?!\}\})[^'])*(?<![\w.-])secrets(?![\w-])", re.IGNORECASE)


def load(path):
    """The YAML file with every scalar as a string, so that `true`, `"true"` and an alias of it are the same."""
    data = yaml.load(path.read_text(encoding="utf-8"), Loader=yaml.BaseLoader)
    if not isinstance(data, dict):
        raise ValueError("not a mapping")
    return data


def mapping(value):
    return value if isinstance(value, dict) else {}


def uses_secret(node):
    if isinstance(node, dict):
        return any(uses_secret(part) for item in node.items() for part in item)
    if isinstance(node, list):
        return any(uses_secret(item) for item in node)
    return bool(SECRET.search(node))


def steps_of(root, steps, seen=()):
    """The steps with those of the local composite actions they use."""
    for step in steps if isinstance(steps, list) else []:
        step = mapping(step)
        yield step
        local = re.match(r"(?:\./|\$/)(.*)", step.get("uses", ""))
        folder = (root / local[1]).resolve() if local else None
        if folder is None or folder in seen:
            continue
        files = [folder / name for name in ("action.yml", "action.yaml") if (folder / name).is_file()]
        if not files:
            raise ValueError(f"no action.yml for uses: {step['uses']}")
        yield from steps_of(root, mapping(load(files[0]).get("runs")).get("steps"), (*seen, folder))


def action_of(step):
    return step.get("uses", "").split("@")[0].strip().lower()


def cache_step(step):
    """Why a step asks for a cache, or None."""
    action = action_of(step)
    inputs = {key.lower(): value for key, value in mapping(step.get("with")).items()}
    if action.startswith("actions/cache/") or action == "actions/cache":
        return action
    if action in CACHE_OFF:
        key, off = CACHE_OFF[action]
        if inputs.get(key) != off:
            return f"{action} without {key}: {off}"
    if inputs.get("cache", "") not in ("", "false"):
        return f"{action} with cache: {inputs['cache']}"
    return None


def other_commit(step):
    inputs = {key.lower(): value for key, value in mapping(step.get("with")).items()}
    return action_of(step) == "actions/checkout" and bool(inputs.get("ref") or inputs.get("repository"))


def called_with_cache(root, job):
    """The jobs of the workflow of this repository that the job calls, without those that have `cache-mode: none`
    (rule 3)."""
    local = re.fullmatch(r"(?:\./|\$/)(\.github/workflows/[^/@]+)", job.get("uses", ""))
    called = load(root / local[1]) if local and (root / local[1]).is_file() else {}
    return [name for name, inner in mapping(called.get("jobs")).items()
            if mapping(inner).get("cache-mode", called.get("cache-mode")) != "none"]


def check_workflow(root, workflow):
    """The problems of one workflow."""
    default = workflow.get("cache-mode")
    if default is not None and default not in MODES:
        yield f"unknown cache-mode: {default}"
    jobs = {name: mapping(job) for name, job in mapping(workflow.get("jobs")).items()}
    # `secrets` of a job that calls a workflow: `inherit` or a mapping.
    signed = uses_secret(workflow.get("env", "")) or any(
        "environment" in job or "secrets" in job or uses_secret(job) for job in jobs.values())
    for name, job in jobs.items():
        mode = job.get("cache-mode", default)
        if "cache-mode" in job and mode not in MODES:
            yield f"job {name}: unknown cache-mode: {mode}"
        if mode == "none" and (called := called_with_cache(root, job)):
            yield f"job {name} has cache-mode: none and calls a workflow with a cache in job {', '.join(called)}"
        steps = list(steps_of(root, job.get("steps")))
        if signed:
            why = "a job of this workflow has an environment or a secret, and signed builds start from scratch"
            if mode != "none":
                yield f"job {name} needs cache-mode: none ({why})"
            for reason in filter(None, map(cache_step, steps)):
                yield f"job {name} uses no cache: {reason} ({why})"
        elif mode not in ("read", "none") and any(map(other_commit, steps)):
            yield f"job {name} checks out another commit than its run's and needs cache-mode: read or none"


def cache_of(root, workflow, job):
    """What the job may do with the cache (LEVELS), or None when nothing in it asks for one."""
    found = []
    for step in steps_of(root, job.get("steps")):
        inputs = {key.lower(): value for key, value in mapping(step.get("with")).items()}
        if cache_step(step):
            only_reads = action_of(step) == "actions/cache/restore" or (
                inputs.get("cache-read-only") == "true" and inputs.get("cache-write-only", "false") == "false")
            found.append("read" if only_reads else "write")
        elif action_of(step) in CACHE_OFF:
            found.append("none")
    local = re.fullmatch(r"(?:\./|\$/)(\.github/workflows/[^/@]+)", job.get("uses", ""))
    if local and (root / local[1]).is_file():
        called = load(root / local[1])
        found += filter(None, (cache_of(root, called, mapping(inner)) for inner in mapping(called.get("jobs")).values()))
    elif "uses" in job:  # a workflow of another repository, which can do all that the mode allows
        found.append("write")
    if not found:
        return None
    mode = job.get("cache-mode", workflow.get("cache-mode"))
    limit = mode if mode in ("none", "read") else "write"
    return min(limit, max(found, key=LEVELS.index), key=LEVELS.index)


def check_table(root, workflows):
    """The problems of the table in DOC; its rows are | `<file>`: `<job>`, `<job>` | whose code | **<level>** … | why |."""
    if not (root / DOC).is_file():
        yield "the file with the table of the caches is missing"
        return
    actual = {(file, name): cache_of(root, workflow, mapping(job))
              for file, workflow in workflows.items() for name, job in mapping(workflow.get("jobs")).items()}
    listed = set()
    for line in (root / DOC).read_text(encoding="utf-8").splitlines():
        if not re.match(r"\| *`[^`]+\.ya?ml`", line):
            continue
        cells = line.split("|")
        file, *names = re.findall(r"`([^`]+)`", cells[1])
        level = re.match(r" *\*\*(\w+)\*\*", cells[3]) if len(cells) == 6 else None
        if not names or not level or level[1] not in LEVELS:
            yield f"cannot read the row of {file}: | `<file>`: `<job>` | whose code | **none, read or write** | why |"
            continue
        for job in ((file, name) for name in names):
            if job not in actual:
                yield f"no job {job[1]} in {file}"
            elif job in listed:
                yield f"job {job[1]} of {file} is in the table twice"
            elif level[1] != (actual[job] or "none"):
                yield f"job {job[1]} of {file}: the table says {level[1]}, the workflow {actual[job] or 'none'}"
            listed.add(job)
    for (file, name), level in actual.items():
        if level and (file, name) not in listed:
            yield f"job {name} of {file} is not in the table (cache: {level})"


def main():
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else pathlib.Path(__file__).resolve().parent.parent)
    files = sorted(p for p in (root / ".github/workflows").glob("*") if p.suffix in (".yml", ".yaml"))
    errors = [] if files else ["::error::no workflow in .github/workflows"]
    workflows = {}
    for path in files:
        try:
            workflow = load(path)
            problems = list(check_workflow(root, workflow))
            workflows[path.name] = workflow
        except (ValueError, yaml.YAMLError) as e:
            problems = [f"cannot be checked: {' '.join(str(e).split())}"]
        errors += [f"::error file={path.relative_to(root).as_posix()}::{problem}" for problem in problems]
    # The table is compared when every workflow could be read: one that calls an unreadable one has no answer.
    if len(workflows) == len(files):
        errors += [f"::error file={DOC}::{problem}" for problem in check_table(root, workflows)]
    for line in errors:
        print(line)
    if errors:
        return 1
    print(f"{len(files)} workflows: signed builds use no cache, and builds of other commits write none; {DOC} agrees.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
