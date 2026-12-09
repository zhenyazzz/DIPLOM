---
name: task
description: >-
  Run the /task factory loop: approve acceptance criteria, tester subagent writes
  failing task specs, developer implements, mvn on the changed module until green
  (max 5), open PR, fix CI, review subagent.
---

# /task — factory loop

Work under `Project Portfolio Optimization System/`. Git root is repo root (`e:/DIPLOM`). Do not push `main`. Do not commit unless the user asks (except when the user explicitly wants the PR created with commits).

Factory tooling (scripts, postman, e2e) lives in `factory/`. Skills stay in `.cursor/skills/`.

## Hard constraints

- Never weaken/delete/skip tests to go green; never lower coverage threshold below 70% changed lines (CI enforces coverage).
- Do not build or rebuild Docker images for Java services. Do not run `stand-build.sh` or `--rebuild-changed`.
- Run a changed service locally: `mvn -pl <module> spring-boot:run` on JDK 25, against Postgres/Redis/Kafka if those containers are already up. A task including its tests stays around 10 minutes.
- Do not edit `.github/` unless the task explicitly requires it and CODEOWNERS review is expected.
- Markdown: only `AGENTS.md`, `.cursor/rules/*.mdc`, `.cursor/skills/**/SKILL.md`.
- **Do NOT run Semgrep / gitleaks / Trivy / heavy coverage analysis locally.** Those are CI-only.

## Local vs CI

| Where | What runs |
|-------|-----------|
| **Local agent loop** | Unit tests → integration tests of the changed module → curl against the local JVM → if UI-visible: Playwright or browser |
| **CI only** | Semgrep, gitleaks, Trivy, coverage gates, tests-not-weakened, heavy lint/formatters |

Local gate is `mvn` on the changed module. Coverage gate is CI-only (`--coverage` only when asked).

## Run model

Java services are local processes. Do not build images.

| When | Command | What |
|------|---------|------|
| Tests | `mvn -pl <module> -am test -Dtest=…` | Only the changed module, JDK 25 |
| After code, if a live call is required | `mvn -pl <module> spring-boot:run` | That service only. Postgres/Redis/Kafka stay as already-running containers |

## Workflow

1. **Infra only if the call needs it** — reuse Postgres, Redis, and Kafka when they are already up. Do not start or rebuild app containers.
2. **AC** — Write acceptance criteria. Show them. Wait for explicit user «да» / approval before coding.
3. **Tester subagent** (clean context: AC + contracts/OpenAPI/UI only — **no implementation files**):
   - Add **task** specs only (JUnit, `factory/e2e/tasks/*.spec.ts`, `factory/postman/.../tasks/`).
   - Specs must fail on current code when the feature is missing.
   - Do **not** change baseline smoke (`factory/e2e/smoke/`, `factory/postman/collections/ppo-smoke` root).
4. **Developer** — Implement until AC are met. Prove it with `mvn` on the changed module. If a live call is required, start that service with `spring-boot:run`. Do not build an image.
5. **Gate loop** (max **5**) — local path only, **DoD order**:
   - `repro → unit → integration` of the changed module must be green before any live call.
   - Run that module's tests directly. Do **not** pass `--coverage` locally unless the user asks. Do not rebuild images and do not wait on a full stack.
   - On red: read the surefire report, fix, re-run that module.
   - **Live proof (required for done):** curl against the local JVM → response; then side effects in **logs + DB/Redis**. Save raw samples under `factory/e2e/evidence/<task-or-pr>/`.
   - If change is UI-visible: browser/Playwright against AC + Network status + screenshots in evidence; CLI login alone does **not** count as UI proof.
   - After 5 failures: stop and report what is red and why.
6. **PR** — Only after DoD evidence exists. Branch from `main` (or agreed base), commit (when asked), open PR with **`## DoD evidence`** (Local cmd+result, Stand CLI table with side effects, UI table if applicable, honest **Not verified**). Visuals/links to evidence files — not prose. Also matrix «criterion → test».
7. **CI red** — Wait for PR CI (scanners + coverage + tests-not-weakened). Fix scoped issues on the PR branch; still do not run scanners locally. CI green without DoD evidence blocks A–C still = not done.
8. **Review subagent** — Diff-only review; address findings; re-run the changed module's tests; refresh evidence if behavior changed.

## Commands cheat-sheet

```bash
# tests of the changed module only (JDK 25)
mvn -pl services/domain/domain-impl -am test "-Dtest=TheTaskTest"

# one service locally, no image
mvn -pl services/domain/domain-impl spring-boot:run
```

## Report

Do not claim done while the changed module's tests are red.

## DoD evidence (required in PR body)

See always-applied rule `.cursor/rules/dod-evidence.mdc`.
GitHub form: `.github/pull_request_template.md` (Summary + AC→tests + DoD evidence + Not verified + evidence path).
Fill that template; do not invent alternate PR layouts.
Evidence path: `factory/e2e/evidence/<pr-or-task>/`. No PR / no «done» without A+B (+C if UI).
