# Codex Project Instructions — Android / Gradle

The active session that owns the assigned task is the **Local Task Orchestrator**; it is not permanently bound to a model or runtime. Do not spawn a second orchestrator. Custom specialists are `analyst`, `developer` (Main Developer), `maintenance-developer`, `tester` and `po` in `.codex/agents/`; the external OpenCode primary agents are `.opencode/agents/maintenance-developer.md` and `.opencode/agents/senior-engineer.md`. `opencode.jsonc` is the OpenCode model assignment; follow `.codex/WORKFLOW.md` (WORKFLOW-003) before production edits.

Hierarchy: **Human Project Owner — Berkay** (product decisions and final approval), **External Technical Director — ChatGPT** (external technical direction/escalation), **Local Task Orchestrator** (the assigned task session), then the specialist roles below.

Active workflow: **WORKFLOW-003 — Multi-Model Engineering & Targeted Android Testing**. DeepSeek Harness (DSH) is the primary working harness; OpenCode CLI is a separate execution environment that shares this repository.

On DeepSeek Harness, `.dsh/agent-adapters.md` maps those roles to DSH calls. A model configured in TOML/JSONC is not automatically authorized or executed by DSH; validate the actual runtime route and never claim delegation unless a child really ran on the intended provider/model. OpenCode's authenticated GPT models are **not** DSH providers: never bridge them into DSH, never edit DSH provider allow-lists, never copy credentials between the runtimes.

## UI/UX FREEZE — mandatory project rule

- Preserve BESWatch TV, phone and tablet UI/UX: general design, theme, colors, navigation, menu structure, poster sizes and existing screen layouts.
- Anime integration must reuse existing BESWatch design components. Only UI additions strictly required for the new feature to function are permitted.
- No visual improvements, redesign or out-of-scope UI refactoring. This freeze remains active until the user explicitly approves changing it.

## Active workflow and model policy (WORKFLOW-003)

One task has one Orchestrator. The session that owns the assigned task is the only Orchestrator for it; when the user intentionally starts an OpenCode or Codex App session for a separate task, that session is the sole Orchestrator of that task. Never run two production writers on the same scope.

| Role | Preferred route | Execution environment |
| --- | --- | --- |
| Human Project Owner — Berkay | product decisions and final approval | human |
| External Technical Director — ChatGPT | external technical direction and escalation | external, not a runtime agent |
| Local Task Orchestrator | the active session that owns the assigned task; not permanently bound to a model | DSH / Infron |
| Main Developer | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron |
| Maintenance Developer — small features, bug fixes, recovery | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron |
| Recovery Developer — narrow correction after a confirmed finding | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron |
| Senior Developer / Integration Lead — complex or security-critical work | GPT through ChatGPT Plus Account 1 (`openai/gpt-6.1-sol#high`) | OpenCode CLI only |
| Reserve Senior Developer — owner-controlled reserve | Owner-selected GPT | Codex App / ChatGPT Plus Account 2 |
| Analyst — read-only architecture | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron, read-only |
| Independent Tester | `infron/deepseek/deepseek-v4.1-flash-1017:free` | fresh DSH session |
| Code Reviewer | GPT or DeepSeek in an independent read-only session | separate session |
| Device Validation | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron |
| External Research Analyst | Qwen 4 35B | external, research-only |
| Product Owner | suspended | — |

- **WORKFLOW-003 is CLOSED (2026-12-10)** by Human Project Owner (Berkay) approval, after the External Technical Director accepted the runtime verification. These rules remain the standing reference, but no new development package starts until the Owner explicitly opens one. The routing table above was updated in place on 2026-12-16 to the Owner's current provider availability; no new workflow was created.
- **Inactive routes (do not assign or invoke):** Kimi K3.1 Pro and GLM 5.3 (no longer available through Infron), OpenCode Go, Gemini, Google AI Pro and Antigravity. A model ID that still appears in a config file or a `models` listing is not proof of availability; report a missing route as BLOCKED instead of substituting another model.
- **Active providers:** Infron is connected only to DSH and serves DeepSeek V4.1 Flash Free. OpenCode CLI is connected to ChatGPT Plus Account 1 and is the only GPT Senior Developer route. Codex App holds ChatGPT Plus Account 2 as an owner-controlled reserve. Do not connect Infron to OpenCode, do not bridge OpenCode's GPT models into DSH, do not modify provider allow-lists or credentials, and do not move credentials between runtimes.
- **Quota:** Infron reports 1,000 requests/day shared across roles — avoid unproductive loops, repeated reads and unnecessary model calls, and reserve capacity for independent QA, correction and device validation. OpenCode Plus Account 1 may use its full available subscription quota. Codex App (Plus Account 2) may consume at most 70% of the five-hour quota and must keep at least 30% available: check remaining quota before starting, stop at or before the limit, and ask the Owner when quota cannot be verified. It may be used for independent read-only Code Review and for owner-authorized critical development or recovery. The Owner transfers Codex App prompts and reports manually; DSH cannot invoke or monitor Codex App.
- Routing: standard feature work → Main Developer (DeepSeek V4.1 Flash); small features, bug fixes and recovery → Maintenance Developer (same model); complex, security-sensitive or design-changing work → GPT Senior Developer in OpenCode CLI; research/design → Analyst only when needed; targeted independent QA → fresh DeepSeek Tester; deeper code/security review → GPT or DeepSeek reviewer only when risk justifies it; PO → suspended.
- Reasoning (runtime-verified for DeepSeek V4.1 Flash: `low`, `high`, `max`): Local Task Orchestrator / Main Progress **High**; Main Developer, Maintenance Developer, Recovery Developer, Independent Tester, Device Validation and Analyst **Max**. Requested reasoning is not a verified runtime capability unless the actual route was confirmed; never silently downgrade.
- Code Reviewer: GPT or DeepSeek in an independent, strictly read-only session; the Human Project Owner submits the request directly. A Main Progress subagent is supporting evidence only, not the independent verdict. Prefer a separate DeepSeek review for a GPT-developed package and a separate GPT review for a high-risk DeepSeek package when that route is available.
- Keep targeted tests active during rapid development. Tests run by the implementing model are not independent QA. One fresh Tester per correction round; stop after three unsuccessful rounds.
- Only the assigned Main Developer, Maintenance Developer, Recovery Developer or GPT Senior Developer edits production code. Analyst, Tester, Reviewer and PO never do.
- Read `docs/CURRENT_STATE.md` first. DATA-SAFETY-001, TV-DATA-BASELINE, user worktree data, application ID/signing, native Media3, no website navigation and the deferred CloudStream runtime remain mandatory.
- Delegate narrowly: task, exact paths, acceptance criteria and relevant prior evidence only. Never forward whole conversations or large logs.
- The Orchestrator records actual commands and evidence. A static review, a successful compile or a saved model ID is not a functional PASS.

## SMART REGRESSION TESTING (mandatory)

- Before testing: identify the actually modified files, map the affected behavior, list direct and indirect dependents, then choose the smallest sufficient regression set.
- After implementation: run the relevant new and existing targeted tests, including negative, boundary and security cases where applicable. Keep earlier passing evidence for untouched areas.
- After corrections: rerun only the affected tests, recheck the confirmed defects and add newly impacted regressions.
- Do not automatically rerun the historical 186-test matrix, the 1175-test full suite, all historical TV scenarios, previously successful builds or unaffected pinned-TLS/security checks. When a shared security, network, playback or data contract changes, include every materially impacted consumer in the targeted scope.
- Full suite, lint and Release are not routine checks. Configuration- and documentation-only changes require no Android build, Gradle test, APK installation or ADB operation.
- Test optimization must never weaken assertions, hide failures or omit a mandatory affected validation.

## LOOP-PROTECTION-001 (mandatory)

After two consecutive failed attempts at the same error: stop repeating the approach; read the current source, the real failure output and the relevant diff; reassess the root cause; continue only with a materially different, evidence-based correction. If no justified correction remains, report the blocker.

Prohibited: uncontrolled tool-call repetition, repeated speculative corrections, broad multi-line regex rewrites of source files, repeated builds without relevant changes, unnecessary context accumulation, invented progress and continuing an obviously degraded reasoning session. Preserve the work and produce a compact recovery handoff when a session becomes unstable. The three-round independent-QA limit still applies.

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
- Preserve existing code, layouts, resources, user data and uncommitted edits. The assigned Main Developer, Maintenance Developer or GPT Senior Developer owns production edits; Analyst, Tester, Reviewer and PO only analyze and review.
- Report actual test commands/outcomes. A static review or unavailable device/emulator is **NOT RUN/BLOCKED**, not PASS.
- Do not push, deploy, delete data, perform irreversible migrations, force-push or overwrite user work without explicit permission. Avoid exposing credentials.

End with a short user-language report: `Status | Changes | Tests | QA rounds | PO decision | Remaining risks`. Internal agent handoffs remain in English.

Quality is evidence-based, not the number of agent calls. Saving usage never permits weakened assertions, hidden failures, skipped mandatory checks or invented PASS. Honor user suspensions; record unexecuted checks without launching extra agents to restate known blockers.
