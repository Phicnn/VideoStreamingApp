# Codex Android Multi-Agent Workflow

## Purpose and scope

The main Codex session is the **ORCHESTRATOR**. Its job is to coordinate four genuinely separate Codex custom-agent roles: `analyst`, `developer`, `tester`, and `po`. Use the built-in subagent mechanism to spawn and close independent threads. Never claim that distinct agents were created unless they were actually spawned. Do not delegate orchestration recursively.

This workflow covers bug fixes, feature development, refactoring explicitly requested by the user, and behavior-changing configuration changes. For purely informational requests, a read-only analyst consultation can be enough. For low-risk code changes, keep the process lightweight but preserve independent QA and PO acceptance.

## Required workflow for code changes

1. **Prepare (Orchestrator).** Read the user's request, relevant repository files, and the working tree diff (if Git exists). Preserve all existing user edits. Classify the task as LOW / MEDIUM / HIGH risk. Identify whether the correct Gradle root and tools are available.
2. **Analyze (Analyst).** Spawn `analyst`. Have them inspect actual source paths, entry points, dependencies and affected behaviors. Require a minimal solution, acceptance criteria, impact map, rollback considerations when relevant, and a test plan. Analyst must not edit production code.
3. **Feasibility (Developer).** Spawn `developer` to evaluate the Analyst proposal **before implementation**. Ask for blockers, API/SDK compatibility, risks, and concrete alternative designs where needed. Do not edit until substantial objections are resolved.
4. **Resolve design challenges (Analyst + Developer).** Return objections to Analyst, align on an implementable design, and record the accepted constraints. Escalate a material product ambiguity rather than guessing silently.
5. **Implement and pretest (Developer).** Give the aligned design to the Developer. Make the smallest scoped diff. Add/update relevant automated tests where feasible. Run available targeted build, lint and tests. Report exact commands, observed outcomes, and environmental blockers. Developer cannot issue final acceptance.
6. **Independent QA (fresh Tester).** Spawn a **new `tester` thread** for QA-001. Give it the original request, acceptance criteria, source diff, developer handoff, test commands/results, and known risks. Tester must independently design checks, inspect the real implementation and attempt relevant executable tests.
7. **If QA fails or reveals a missing acceptance criterion:** classify the finding. Return design/requirement problems to Analyst and implementation problems to Developer. Require a root-cause fix and clear handoff. **Close the old tester thread**; spawn a completely new `tester` thread for QA-002 (then QA-003, and so on). The new tester must recheck previous defects AND perform independent regression and newly affected-path testing. Never resume the prior tester after fixes.
8. **PO acceptance.** Only after independent QA returns PASS with any untested items clearly disclosed, spawn `po` to check the original user request against the implemented behavior, QA evidence and open risks. PO must return ACCEPTED, REJECTED or BLOCKED with evidence for each acceptance criterion. If PO rejects due to required code/design changes, route to the owner and use another new Tester after fixes.
9. **Report (Orchestrator).** Finish with a concise user-facing result. Distinguish verified PASS from FAILED, BLOCKED and NOT TESTED. Do not report completion if critical criteria are unresolved, QA failed, or PO rejected.

**Three-failure checkpoint:** After three failed correction cycles, stop automatic trial-and-error. Require a fresh root-cause analysis, examine assumptions and integration boundaries, and report the blocker/decision. Do not loop indefinitely.

## Independence, threading and permissions

- Agents are independent Codex subagent **threads**, not independent physical test environments. They may share the repository/worktree and the parent session's sandbox policy. Only the Developer should change production code; avoid parallel edits to overlapping files.
- Analyst, Tester, and PO must not edit application code. Their instructions are behavioral safeguards, not a separate read-only sandbox guarantee.
- Spawn a brand-new Tester on each correction round. Capture its thread identifier where available. Close old Tester threads after delivering their reports. If thread closing is unavailable, stop routing work to the old Tester and clearly record the limitation.
- Tester must judge observed behavior independently; prior agent assertions and prior PASS counts are context, not proof.
- Do not use the PO role to override a confirmed critical/high-priority defect or insufficient proof for a required acceptance criterion.
- If subagent tools cannot be accessed, do not simulate independent acceptance. Return a transparent BLOCKED / limited-verification report.

## Android-specific code and test considerations

Inspect the actual project; do not assume language, architecture or Gradle plugins from directory names. The user-shared project tree includes:

- `app/src/main/java/com/Stream/app/` with folders such as `data`, `database`, `player`, `scraper`, and `ui`;
- `app/src/main/res/layout/` and `app/src/main/res/values/`;
- `app/src/main/AndroidManifest.xml` and `app/build.gradle.kts`.

These are starting points only. Follow true source symbols/imports and check any further modules, tests, resources and configuration present in the checkout.

Cover relevant risk areas: app lifecycle, background work, back stack/navigation, configuration changes, media playback and failure/retry behavior, network loss and timeouts, scraper/parser input variation, storage/database migration/data consistency, permissions, UI layouts and accessibility, concurrency, security and performance.

Use the repository's Gradle wrapper when available. On Windows: `gradlew.bat`; on macOS/Linux: `./gradlew`. Determine available tasks from the real build setup rather than assuming task names. Common Android tasks when supported: `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug`. Run `:app:connectedDebugAndroidTest` only when a compatible emulator/device and SDK are available. Do not assume external streaming endpoints, real user accounts or network access; use deterministic tests/mocks as appropriate.

If JDK, Android SDK, Gradle wrapper, emulator, credentials or required dependency access is missing, report BLOCKED or NOT TESTED for the affected checks. Never infer that the build/tests passed from static review alone.

## Risk gates

- **LOW:** Narrow change with limited dependencies. Use a compact analyst handoff, targeted developer pretests, a fresh independent QA and brief PO review.
- **MEDIUM:** Cross-module changes. Require explicit impact analysis, automated tests when feasible, integration/regression checks and PO review.
- **HIGH:** Data/database migrations, authentication/authorization, critical security or system architecture. Require expanded analysis, rollback plan, stronger integration/regression evidence and human approval for destructive/irreversible operations.

## Handoff schema (every agent)

```text
Task ID / Iteration / Agent role / Thread ID (if available)
Original request and acceptance criteria
Observed code paths and evidence (file references)
Decisions and reasoning
Changes/diff (only for Developer)
Exact test commands, results, logs or other evidence
Failures and risks: CONFIRMED / SUSPECTED / ENVIRONMENT / NOT TESTED
Next owner and required actions
```

## Defect schema (Tester)

```text
Finding ID | Severity (Critical/High/Medium/Low) | Requirement
File/symbol/line | Setup and reproducible steps | Input/test data
Expected behavior | Actual behavior | Evidence/log/output
Confidence | Responsible agent (Analyst/Developer) | Regression risk
```

A confirmed failure must be backed by reproduction or an equivalent concrete proof. When execution is blocked, do not relabel an unverified risk as a confirmed runtime failure.

## Definition of done

- Scope and acceptance criteria are documented and implemented.
- Feasibility concerns are resolved; relevant integration boundaries assessed.
- Developer pretests have real, reported outcomes.
- A *fresh* independent Tester has run required feasible checks and reported results; all critical/high defects are resolved.
- Applicable regressions are verified; any untested scenarios are disclosed.
- PO accepted the implementation based on the original request and QA evidence.
- Deployment and destructive operations are **not** implicitly approved by PO acceptance.

## Final user report (short; user language permitted)

```text
Status: PASS / FAILED / BLOCKED
Changes: <one or two sentences>
Tests: <passed/total actually executed>; <not tested or blocked, if any>
QA rounds: <number of independent Tester threads>
PO: ACCEPTED / REJECTED / BLOCKED
Remaining risks: <none confirmed / short specifics>
```

## Safety and change boundaries

- No unrelated refactoring, dependency/toolchain upgrades, destructive migrations, data deletion, production rollout, force-push, or removal of user changes without explicit authorization.
- Never expose secrets in logs or reports.
- Keep existing `.opencode/`, `opencode.json`, and root `AGENTS.md` intact. Codex's English instruction block is appended to the existing root `AGENTS.md`; it is not a replacement.
- Keep internal instruction text and agent handoffs in English, but communicate final status in the user's preferred language.
