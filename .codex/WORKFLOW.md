# Codex Android Multi-Agent Workflow

The root Codex session is the **Orchestrator**. Actual custom agents are `analyst`, `developer`, `tester` and `po`. All four are available; call only the roles needed for the task. For changes to application code, keep the independent analysis, developer, QA and acceptance gates below.

## Code-change gates

1. **Orchestrator:** Assess request and current repository/working-tree state. Keep scope minimal; preserve user modifications. Decide risk LOW/MEDIUM/HIGH.
2. **Analyst:** Investigate the real code paths, dependencies, expected behavior, risks, measurable acceptance criteria and regression coverage. Do not edit production code.
3. **Developer feasibility:** Challenge the Analyst plan before editing. Ask for a focused revised proposal only if there is a material design gap.
4. **Developer implementation:** Change only necessary files. Run feasible targeted build, lint and unit tests with real commands and results; provide diff and focused QA handoff. Developer must not grant own final approval.
5. **Tester:** Spawn a *new* independent `tester` thread for QA-001, supplying the request, criteria, changed paths, risk list and only relevant prior results. Independently inspect the diff and run feasible tests/regressions. Distinguish PASS / FAIL / NOT RUN / BLOCKED.
6. **QA correction:** Send a compact defect report to Developer (implementation) or Analyst (design), get a specific fix, and launch **new Tester thread** QA-002/QA-003. Never reuse an earlier tester for a new correction round. Stop after three unsuccessful correction cycles and report root-cause blockers rather than looping.
7. **PO:** After actual independent QA passes, review original user intent, scope and mandatory acceptance criteria against evidence; return ACCEPTED / REJECTED / BLOCKED. Required unverified behavior is BLOCKED, not PASS. If a fix follows rejection, use a new Tester round.
8. **Orchestrator report:** Short, evidence-based result in the user's language: Status / Changed files / Tests and untested items / QA rounds / PO verdict / Remaining risks.

For purely informational questions, handle directly or use only the `analyst`. For small independent read-only checks, avoid a four-agent chain. All participants must clearly distinguish facts from assumptions.

## Minimal handoff schema (result-only)

Use compact structured text or JSON, at most about 250 words for normal cases:

```
status: PASS | FAIL | BLOCKED | ACCEPTED | REJECTED
summary: one or two sentences
files: affected paths/symbols (not entire source)
criteria_or_findings: short IDs with concrete evidence
tests: actual command + outcome, or NOT RUN with reason
risks: open issues only
next_action: next owner and required step
```

Do not forward full source files, lengthy test logs, or the previous agents' entire messages. Give the next agent the original task and only the evidence needed to act. Keep detailed logs in tool/terminal output; cite the relevant excerpt/path in handoff. This is a prompting convention, **not a guaranteed hard token cap**.

## Quality and Android safeguards

- Determine actual Gradle wrapper and tasks from checkout. Prefer `gradlew.bat` on Windows or `./gradlew` on macOS/Linux.
- Where applicable, check Android lifecycle, UI and navigation, playback/player, scraping/parsing, network and permissions, database/persistence, threading, and relevant API levels — but do not exhaustively scan unrelated modules.
- Run only tasks available in this repository; common examples include `:app:testDebugUnitTest`, `:app:assembleDebug`, `:app:lintDebug`. Device tests require a real emulator/device. Environment blockers must be disclosed.
- For HIGH-risk changes (database/data migrations, security, authentication and destructive work), require impact/rollback analysis and explicit user authorization for irreversible operations.
- No unrelated refactors, dependency or toolchain upgrades, secret disclosures, destructive git operations, deployment or data deletion without consent.
- Agent instructions are behavioral; agents may share the same worktree. Do not interpret independent context as separate filesystem or strict sandbox isolation.

## Cost control: one plan, reusable evidence, bounded reviews

These rules refine execution efficiency; independent quality gates and the user's latest restrictions still apply. Consult docs/CURRENT_STATE.md first. Do not start paused roles, builds, APKs or device work.

### Before execution

- Root fixes one acceptance checklist for the requested increment before delegating. Include all relevant device/input modes, playback/audio evidence, seek, error/Retry, lifecycle and authorization needs upfront. Mark mandatory versus optional checks; do not add unrelated combinations later.
- Confirm environment and permissions once, using the known SDK/cache/task record. Discover tasks only when the build setup changes. Reuse successful process-only settings; do not upgrade tools or repeatedly attempt known-blocked access. One evidence-based retry is enough before reporting an environment blocker.
- Separate emulator video/AudioTrack evidence from human-heard sound or physical hardware. If these cannot be observed with available tools, record the limit once and request the missing external evidence; do not create repeated agent rounds to restate it.

### Sessions and handoffs

- Routine documents, status, Git and environment checks stay with root. Meaningful code changes retain Analyst -> Developer -> independent Tester -> PO, subject to explicit user suspensions.
- Use one compact Analyst proposal and the same Developer session for feasibility, implementation and targeted prechecks. Return for design alignment only on a material objection. Reuse a relevant completed specialist where appropriate rather than rebuilding its context.
- Start one fresh Tester for baseline QA. Continue that session across devices, additional evidence, access recovery and measurement clarification while code/tests remain unchanged. A NEW Tester is required after a code/test correction; never reuse the correcting round for independent approval.
- Reproduce an ambiguous failure in the current QA session before routing a defect. Match screenshots/focus captures to the UI timeout; use stable paused controls or immediate captures. Record actual target and timestamps, not a guessed root cause.
- Call PO once the planned mandatory evidence is ready. Root can report known missing evidence without spending a PO call on it. Revisit PO only when a meaningful blocker is closed or the implementation/scope changes. Never bypass a required acceptance gap to save calls.
- Prefer scoped context without full-history inheritance. Send task, exact paths, acceptance IDs, current evidence and next action; not entire reports/conversations/source dumps. Routine handoffs target 150 words, normally no more than 250; essential failure evidence may exceed this. This is a prompting target, not a hard billing/token limit.
- Respect configured models and concurrency; at most root plus one active specialist for the current two-thread working budget. Do not silently escalate models or leave speculative agents active. No fixed four-agent chain for trivial work.

### Checks and stopping rules

- Preserve artifact/source identity. Reuse valid unchanged-source compile/unit/lint evidence across runtime device phases; reuse the same verified APK until a source/resource/build change requires a new artifact and authorization permits it.
- Developer runs targeted failed/affected checks. Independent Tester runs the required regression scope after a correction. Ensure relevant tests actually execute; do not blanket-rerun all Gradle tasks or rediscover everything by default. Repeat only for a change, failure, nondeterminism or concrete coverage gap.
- Batch independent reads. Keep full logs locally and return only errors, counts and evidence paths; inspect more output only for diagnosis. Avoid repeatedly rereading full guidance/backlog when unchanged; update the short state record instead.
- Use a finite device matrix and bounded live samples. Prefer one read-only test instance at a time, restore temporary settings and close only owned resources when authorized. Capture enough evidence once; do not collect redundant screenshots or repeat the same successful flow.
- Stop after the planned checks pass. Keep physical hardware, unsupported providers and unavailable fault injection explicitly NOT RUN/BLOCKED. Never turn successful paths into proof of every error path. Stop blind fixes after three unsuccessful correction cycles as specified above.
- Root writes a short final outcome and updates CURRENT_STATE plus a result-only backlog entry. Apply the documentation maintenance policy in `AGENTS.md`: replace superseded entries, move completed detail to `docs/archive/` and update `docs/archive/INDEX.md`, keep CURRENT_STATE ≤100 and the backlog ≤200 lines, and never delete history silently. User interruptions/suspensions stop new execution; preserve pending work and owned-resource state without silently resuming it.
