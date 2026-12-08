---
name: task
description: >-
  Run the /task factory loop: approve acceptance criteria, tester subagent writes
  failing task specs, developer implements, factory/scripts/test-task.sh until green
  (max 5), open PR, fix CI, review subagent.
---

# /task — factory loop

Work under `Project Portfolio Optimization System/`. Git root is repo root (`e:/DIPLOM`). Do not push `main`. Do not commit unless the user asks (except when the user explicitly wants the PR created with commits).

Factory tooling (scripts, postman, e2e) lives in `factory/`. Skills stay in `.cursor/skills/`.

## Hard constraints

- Never weaken/delete/skip tests to go green; never lower coverage threshold below 70% changed lines (CI enforces coverage).
- Never docker-build all Java services in parallel. `COMPOSE_PARALLEL_LIMIT=1`. Serial `factory/scripts/stand-build.sh` / `--rebuild-changed` only.
- Full stack **running** at session start is expected and good. The forbidden thing is **parallel rebuild of everything**, not having apps up.
- Do not edit `.github/` unless the task explicitly requires it and CODEOWNERS review is expected.
- Markdown: only `AGENTS.md`, `.cursor/rules/*.mdc`, `.cursor/skills/**/SKILL.md`.
- **Do NOT run Semgrep / gitleaks / Trivy / Sonar / heavy coverage analysis locally.** Those are CI-only.

## Local vs CI

| Where | What runs |
|-------|-----------|
| **Local agent loop** | Unit tests → integration tests → app checks against the running stand (API smoke / Postman) → if UI-visible: Playwright or browser poke + logs |
| **CI only** | Semgrep, gitleaks, Trivy, Sonar (when connected), coverage gates, tests-not-weakened, heavy lint/formatters |

Default `factory/scripts/test-task.sh` = tests (+ optional stand smoke/e2e). Coverage gate is opt-in (`--coverage`); CI passes it.

## Stand model

| When | Command | What |
|------|---------|------|
| Start of day/session | `factory/scripts/stand-up.sh` | Full stack from existing images (`--no-build`) |
| Images missing (once) | `factory/scripts/stand-build.sh --all` | Serial bootstrap of all app images |
| After coding a task | `factory/scripts/stand-build.sh <svc…>` then `stand-up --services … --no-build` **or** `stand-up --rebuild-changed` | Rebuild/restart **only** changed; rest stays up |

## Workflow

1. **Ensure stand** — If not already up: `factory/scripts/stand-up.sh`. Do **not** default to `--infra-only`.
2. **AC** — Write acceptance criteria. Show them. Wait for explicit user «да» / approval before coding.
3. **Tester subagent** (clean context: AC + contracts/OpenAPI/UI only — **no implementation files**):
   - Add **task** specs only (JUnit, `factory/e2e/tasks/*.spec.ts`, `factory/postman/.../tasks/`).
   - Specs must fail on current code when the feature is missing.
   - Do **not** change baseline smoke (`factory/e2e/smoke/`, `factory/postman/collections/ppo-smoke` root).
4. **Developer** — Implement until AC are met. After code changes:
   - Rebuild **changed services only**: `factory/scripts/stand-build.sh <changed…>` (serial) + `factory/scripts/stand-up.sh --services <changed…> --no-build`
   - or `factory/scripts/stand-up.sh --rebuild-changed`
5. **Gate loop** (max **5**) — local path only:
   - Run `factory/scripts/test-task.sh` (or `.ps1`): unit/IT of affected modules; with stand up, API smoke / Postman; Playwright when UI-relevant.
   - Prefer stand already up; use `--unit-only` only for pure unit scope. Do **not** pass `--coverage` locally unless the user asks.
   - On red: read `factory/reports/test-task.json`, fix, re-run.
   - If change is UI-visible: exploratory browser/Playwright against AC + check app logs → new **task** autotests for findings.
   - After 5 failures: stop and report what is red and why.
6. **PR** — Branch from `main`, commit (when asked), open PR with matrix «criterion → test».
7. **CI red** — Wait for PR CI (scanners + coverage + tests-not-weakened). Fix scoped issues on the PR branch; still do not run scanners locally.
8. **Review subagent** — Diff-only review; address findings; re-run `test-task` (local tests/stand only).

## Commands cheat-sheet

```bash
# start of day
factory/scripts/stand-up.sh

# bootstrap once (serial)
factory/scripts/stand-build.sh --all
factory/scripts/stand-up.sh

# after task
factory/scripts/stand-build.sh identity
factory/scripts/stand-up.sh --services identity --no-build
# or
factory/scripts/stand-up.sh --rebuild-changed

factory/scripts/test-task.sh              # local default: unit/IT + stand smoke/e2e
factory/scripts/test-task.sh --unit-only  # no stand/smoke/e2e
factory/scripts/stand-down.sh
```

## Report

Always treat `factory/reports/test-task.json` as the machine-readable gate. Do not claim done while `passed` is false.
