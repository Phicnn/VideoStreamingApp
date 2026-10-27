# Project Instructions — Android Studio / OpenCode

These rules apply to the entire repository. The primary agent for development work is `orchestrator`.

## Workflow and gates

For every implementation, bug fix, refactoring, or meaningful configuration change:
1. Orchestrator examines the request and risk.
2. Analyst maps current behavior, affected modules, dependencies, risks and measurable acceptance criteria.
3. Developer independently reviews feasibility and design; if necessary sends concerns back for revised analysis before editing.
4. Developer implements only the approved minimal changes and runs feasible preliminary checks.
5. Orchestrator launches a **fresh** tester subagent to independently review requirements, code, tests and regressions. Do not reuse a prior tester session after a fix. Transfer the previous findings as a concise handoff.
6. Failed QA goes back to analyst for requirement/design problems or developer for implementation defects, followed by a fresh tester. After 3 failed correction iterations, stop speculative changes and report root-cause findings/blockers.
7. Only after QA passes, PO verifies user intent, scope and acceptance criteria.
8. Orchestrator reports concise status: `PASS`, `FAILED`, or `BLOCKED`, with changes, actual test evidence, number of QA iterations, PO decision, remaining risks.

Agent definitions live in `.opencode/agents/`.
Do not replace specialist reviews with unverified claims. An agent must not issue the final approval of its own implementation.

## Android / Gradle guidelines

- Inspect this repository first; do not assume it uses Kotlin, Java, Jetpack Compose, XML layouts, a particular test framework or module names.
- Use the **existing Gradle wrapper**, modules, build variants, SDK and project conventions.
- Find actual tasks first (for example, `./gradlew tasks` or `gradlew.bat tasks`) and select only relevant build, lint and test commands available in this project.
- Avoid changing Gradle, Kotlin, Android Gradle Plugin, SDK or dependency versions unless the task requires it.
- Check impacts on manifests, permissions, navigation, storage, database schema, lifecycle, threading, API compatibility and tests when relevant.
- Minimize unrelated refactoring and preserve uncommitted user changes.
- An emulator/device, instrumented test or SDK may be unavailable. Report `NOT RUN` or `BLOCKED`, never invent PASS.

## Safety and evidence

- Never delete user work, secrets, credentials or data. Never push, publish, deploy, use destructive Git commands or execute destructive database migrations without explicit user approval.
- All findings should describe expectation vs observation, exact test inputs, reproduction steps and supporting output/logs where possible.
- A passing test must have actually been executed. Static review is not equivalent to runtime execution.
- Obtain user approval before irreversible operations or critical production actions.
- Keep final reports short; keep detailed evidence in the handoff/session record.

## OpenAI Codex — Multi-Agent Orchestration Rules

**Codex sessions only.** Preserve the existing OpenCode configuration and guidance. When Codex is running, follow this Codex-specific delegation protocol instead of any OpenCode-specific agent delegation instructions. Other project engineering rules remain applicable.

- The **root Codex session is the ORCHESTRATOR**. Do not spawn a separate orchestrator agent or create recursive delegation chains.
- Before changing code, read `.codex/WORKFLOW.md` and follow its gates, handoffs, and verification requirements.
- Use actual Codex subagent tools and the project-scoped roles defined in `.codex/agents/`: `analyst`, `developer`, `tester`, and `po`. Do not merely role-play several independent agents within the main thread.
- For code-changing tasks, follow: **Analyst → Developer feasibility review → Analyst/Developer design alignment → Developer implementation and preliminary tests → fresh independent Tester → PO acceptance**.
- On QA failure, give the relevant Analyst or Developer an evidence-based defect report. Once a correction is ready, close the previous Tester thread and create a **NEW Tester thread** (QA-001, QA-002, ...). Never continue the previous tester thread for a new correction round.
- The Developer cannot provide final approval for their own changes. Require independently verified QA evidence and separate PO acceptance. Never label unexecuted checks as PASS.
- For Android/Gradle work, use the smallest safe scope. Preserve the app's existing UI, layouts/resources, data/database, playback/player, scraper, Android lifecycle, and navigation behavior unless a change is explicitly requested. Check affected interfaces and regressions.
- After **three unsuccessful correction rounds**, stop blind retrying, perform root-cause analysis, reassess the design, and surface the blocker or decision needed. Never run an unlimited fix/test loop.
- Never perform unrelated refactoring, automatic build-tool upgrades, data deletion, destructive database migrations, production deployment, force-push, or reversal of existing user edits without appropriate explicit permission.
- If actual Codex subagent tools are unavailable, report that limitation. Do not claim that independent agents were created; report only the verification actually performed.
- Give the user a **brief final report**, in the user's preferred language, covering: **Status | Changes | Tests | QA rounds | PO decision | Remaining risks**. Internal instructions, handoffs, and agent reports must remain in English.

**Operating principle:** Analyze first. Challenge the design. Implement carefully. Test independently. Verify regressions. Approve with evidence. Report concisely.