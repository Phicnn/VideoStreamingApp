# DSH Agent Adapters

Runtime mapping of this project's Codex specialists (`analyst`, `developer`, `tester`, `po`) onto
DeepSeek Harness (DSH) tooling. This is an adapter, not a second rulebook.

## Precedence

1. `docs/CURRENT_STATE.md` — pause state, latest user direction, evidence status.
2. `AGENTS.md` — root project instructions.
3. `.codex/WORKFLOW.md` — gate order, cost control, stopping rules, handoff schema.
4. `.codex/agents/*.toml` — canonical role behavior contracts.
5. This file — DSH tooling mapping only.

If this file conflicts with items 1–4, those win. Read the TOML for role philosophy; do not duplicate
it here.

## Why this file exists

Codex auto-discovers `.codex/agents/*.toml`. DSH does not load any agent config directory, so the
role text must be injected into every subagent prompt. This file records that mapping and its real
limits, so a later session does not assume capabilities that do not exist.

## What transfers and what does not

| Codex rule | DSH reality |
| --- | --- |
| Role separation analyst/developer/tester/po | Preserved — via prompt text |
| Gate order and independence | Preserved |
| Fresh Tester per correction round | Preserved, and genuinely isolated: one `subagent` call = new context |
| Same Developer session across rounds | Preserved — reuse the agent id with `send_message` |
| Result-only handoff, ~150–250 words | Preserved as a prompting target |
| PASS / FAIL / NOT RUN / BLOCKED discipline | Preserved |
| Stop after 3 failed correction cycles | Preserved — root counts |
| Honoring pauses and suspensions | Preserved — enforced by the pause gate below |
| At most root + 1 active specialist | Preserved as root-level discipline |
| Model pinning (`gpt-6-luna`, reasoning effort) | **Lost** — subagents run on the root model; no per-role model choice except via the `workflow` tool, which is reserved for explicit large fan-out requests |
| Automatic agent discovery | **Lost** — role text is injected per call |
| OS-level read-only for the 3 review roles | **Lost** — replaced by instruction plus the worktree integrity check below |

## Role to spawn mapping

| Role | DSH invocation | Context | Write rights |
| --- | --- | --- | --- |
| `analyst` | one `subagent` | fresh | none (analysis only) |
| `developer` | `subagent`, then `send_message` to the same id for feasibility, implementation and corrections | continuous | owns all source/test edits |
| `tester` | **new** `subagent` for every QA round (QA-001, QA-002, …) | fresh, never reused | none (may read and run builds/tests) |
| `po` | one `subagent`, after independent QA has actually passed | fresh | none |
| root (me) | — | — | docs, `CURRENT_STATE.md`, backlog delta; verifies the worktree |

Forbidden:

- `subagent_fork` for `tester` or `po` — inherited conversation defeats independence.
- Reusing a `tester` agent id for a later correction round.
- Specialists spawning their own subagents or messaging each other; all handoffs pass through root.
- The `workflow` tool unless the user explicitly asks for large multi-agent orchestration.

## Spawn protocol (mandatory prompt blocks)

Every subagent prompt is self-contained and contains, in this order:

1. `ROLE:` line naming the role and copying the exact behavior contract intent.
2. `READ-ONLY:` or `WRITE-OWNER:` declaration.
3. Task, with the concrete question or acceptance criteria to satisfy.
4. Scope: repo root, files/paths that matter, docs to read first.
5. Evidence requirement: what counts as proof; unexecuted work must be reported as NOT RUN.
6. Prohibitions: no edits (review roles), no self-approval, no unverified PASS, no messaging other
   agents, no Gradle/build/device actions that the current pause state forbids.
7. Handoff format: `status | summary | files | criteria_or_findings | tests | risks | next_action`,
   target 150–250 words.

## Round bookkeeping

- Name rounds `QA-001`, `QA-002`, … `QA-00N`; root owns the counter.
- One fresh `tester` per correction round; a correction always triggers a new round.
- After three unsuccessful correction cycles, stop and report the root-cause blocker.
- Call `po` once, when the planned mandatory evidence is ready. Revisit only when a real blocker
  closes or scope changes.
- Reuse valid unchanged-source build/test/lint evidence; never blanket-rerun Gradle.

## Worktree integrity check (read-only enforcement substitute)

Because review agents share the worktree and can technically write:

1. Before spawning an `analyst` / `tester` / `po`, capture `git status --porcelain=v1`.
2. After it returns, re-capture and compare.
3. On an unexpected change, stop and report. Revert with `git checkout -- <path>` **only** when that
   path was clean in the baseline and the change is provably the agent's. Never revert the user's own
   uncommitted work.

## Cost discipline

- At most root plus one active specialist at a time.
- Informational, documentation, Git-status and environment questions: root answers directly, no
  agents.
- Batch independent reads; keep full logs local and return counts, errors and evidence paths.
- Do not start idle or speculative agents to restate a known blocker.
- Load `docs/CURRENT_STATE.md` only, by default. History lives in `docs/archive/`; open an archive file
  or a matching section of `docs/VALIDATION_BACKLOG.md` / `docs/PROJECT_STRUCTURE.md` only when the task
  needs it, and never re-read a document you already loaded in the same session.

## Pause gate

Read `docs/CURRENT_STATE.md` at the start of every session. While it records a pause, do not spawn
`tester` or `po`, do not generate APKs, and do not start device/emulator work. Historical approvals
never resume them; only a new explicit user instruction does.

## Reporting

Root closes each task with the user-language report:
`Status | Changes | Tests | QA rounds | PO decision | Remaining risks`.
Root alone updates `docs/CURRENT_STATE.md` (compact, ≤100 lines) and the open-item
`docs/VALIDATION_BACKLOG.md` (≤200 lines), following the shared documentation maintenance policy in
`AGENTS.md`: superseded entries are replaced, completed detail moves to `docs/archive/` with an
`docs/archive/INDEX.md` row, and history is never deleted silently. Specialists never write those documents.
