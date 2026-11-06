# Codex Project Instructions — Android / Gradle

The primary Codex session is the **Orchestrator**; do not spawn a second orchestrator. Custom specialists are `analyst`, `developer`, `tester` and `po` in `.codex/agents/`. Before editing production code, follow `.codex/WORKFLOW.md`.

On a non-Codex runtime (DeepSeek Harness), `.dsh/agent-adapters.md` maps these four roles onto the available tooling and states its limits; it does not replace `.codex/agents/`.

## Use specialists selectively and minimize token usage

- Read `docs/CURRENT_STATE.md` for current user restrictions, latest evidence and pending work. It is the compact operational record; historical approvals do not override the latest user instruction.
- Documentation-only, informational, Git-status and routine environment checks are handled by root without specialist agents. Keep the independent gates for meaningful application changes when the user has enabled them.
- Apply the cost-control rules in `.codex/WORKFLOW.md`: plan the complete relevant checklist once, continue the same QA session across unchanged-code checks, and invoke PO once the evidence is ready. A fresh Tester is mandatory after a code/test correction, not merely after a tool-access retry or a new device phase.
- Use scoped handoffs without full conversation inheritance when feasible. Respect configured agent models and concurrency; do not silently increase model cost or start idle specialists.
- Informational or trivial questions: answer directly; do not automatically invoke all four agents.
- Code-changing tasks: preserve the existing independent gates: Analyst → Developer design review/implementation → fresh Tester → PO acceptance. Resolve material design objections before editing.
- Delegate narrowly: send the task, affected files, explicit acceptance criteria and only necessary prior findings. Never send complete other-agent conversations or terminal logs.
- Agent responses are **result-only**: concise status, concrete file/symbol refs, tests/evidence, risks and next owner. Send only a focused defect summary to another agent; no unnecessary back-and-forth.
- The root agent integrates results; it must not claim independent tests or reviews occurred unless a real subagent ran them. One fresh Tester thread per correction round; after three failed corrections, stop and report the root-cause blocker.

## Documentation maintenance policy (Codex and DeepSeek)

Applies to the root Orchestrator on both runtimes; specialists never rewrite operational documentation.

- `docs/CURRENT_STATE.md` is the only document loaded by default. Keep it ≤100 lines; it holds current restrictions, the checkpoint, latest evidence and pending work.
- After a meaningful development task: update the current status, record the latest verification evidence, keep active restrictions and pending tasks, and **replace** superseded entries instead of appending reports.
- `docs/VALIDATION_BACKLOG.md` keeps only open requirements, blockers and concise pointers to accepted evidence (≤200 lines). `docs/PROJECT_STRUCTURE.md` describes implemented architecture and changes only when architecture, responsibilities or significant data flows change — never as a development log. Keep it distinct from the V3 target design.
- Move superseded or completed detail to `docs/archive/` before removing it from an active file, preserving dates, counts, decisions and evidence references. Never overwrite the existing byte-identical Phase 1/2 snapshots, never delete history silently, and update `docs/archive/INDEX.md` (topic, date, archive file, heading) when archiving.
- Line targets are maintenance goals, not permission to drop genuinely active information.
- Informational questions, Git-status checks and unchanged project state need no documentation rewrite, and no extra agent is spawned for maintenance.

## Android engineering and evidence

- Inspect the actual repository and Gradle tasks; do not assume modules, build variants or source language.
- Use the existing Gradle wrapper, project conventions and targeted tests. Do not upgrade SDK, Gradle, plugins or dependencies unless requested.
- Preserve existing code, layouts, resources, user data and uncommitted edits. Developer owns production edits; Analyst, Tester and PO only analyze and review.
- Report actual test commands/outcomes. A static review or unavailable device/emulator is **NOT RUN/BLOCKED**, not PASS.
- Do not push, deploy, delete data, perform irreversible migrations, force-push or overwrite user work without explicit permission. Avoid exposing credentials.

End with a short user-language report: `Status | Changes | Tests | QA rounds | PO decision | Remaining risks`. Internal agent handoffs remain in English.

Quality is evidence-based, not the number of agent calls. Saving usage never permits weakened assertions, hidden failures, skipped mandatory checks or invented PASS. Honor user suspensions; record unexecuted checks without launching extra agents to restate known blockers.
