# WORKFLOW-003 migration archive — 2026-12-10

Configuration and documentation migration only. **No Android production source, Android test,
Gradle task, APK, device or user data was touched.** Application milestone status is unchanged:
AUTHORIZED-PROVIDER-001A — AUTHORITY FOUNDATION PASS, PRODUCTION AUTHORIZATION STILL BLOCKED.

## Superseded policy (WORKFLOW-002)

| Work | Provider / exact model ID |
| --- | --- |
| Orchestrator, Analyst, Developer, documentation | `infron/moonshotai/kimi-k3.1-pro:free` |
| Tester / targeted unit and regression QA | `opencode-go/deepseek-v4.1-flash` |
| Product Owner | suspended |

WORKFLOW-002 routed every routine implementation and every correction back to Kimi and asked the
same model to coordinate both development and verification.

## Active policy (WORKFLOW-003)

| Work | Provider / exact model ID | Environment |
| --- | --- | --- |
| Orchestrator | DeepSeek V4.1 Flash, actual available route | DSH |
| Developer (routine) | `opencode-go/deepseek-v4.1-flash` | DSH when authorized, otherwise direct OpenCode CLI |
| Senior Engineer / Integration Lead | GPT via the user's ChatGPT Plus OpenCode connection; exact model chosen by the user | OpenCode CLI only |
| Analyst | `infron/moonshotai/kimi-k3.1-pro:free` | DSH |
| Independent Tester | `opencode-go/deepseek-v4.1-flash` | fresh direct OpenCode CLI session (or a verified fresh DSH route) |
| Code Reviewer | GLM 5.3 via the actual available route | DSH, only when risk justifies it |
| Product Owner | suspended | — |

The GPT model ID was **not** hard-coded: it is not verifiable from the local configuration and the
task forbids guessing. Selection stays with the user in OpenCode.

## Detected environments

- DeepSeek Harness (Desktop profile `desktop`), primary harness; DSH provider allow-list unchanged
  (`opencode-go`, `infron` only at the time of the migration).
- OpenCode CLI **v2.5.0** (`C:\nvm4w\nodejs\node_modules\@opencode\cli\bin\opencode.exe`). Its HTTP
  server cannot spawn inside the current sandboxed tool shell, so `opencode models` could not be run
  here; the model list remains a user-side check.
- Repository branch `app/filmhub-new-architecture`, HEAD `3aceff4`, existing uncommitted work
  preserved.

## Files changed

- `AGENTS.md` — WORKFLOW-003 policy, role table, DSH/OpenCode boundary, SMART REGRESSION TESTING,
  LOOP-PROTECTION-001, ownership of production edits.
- `.codex/WORKFLOW.md` — renamed and rewritten as WORKFLOW-003.
- `.codex/config.toml` — role/model comments refreshed, `max_concurrent_threads_per_session = 2`
  retained.
- `.codex/agents/developer.toml` — route changed to `opencode-go/deepseek-v4.1-flash`; targeted-only
  verification, SMART REGRESSION TESTING, LOOP-PROTECTION-001, runtime-availability rule added.
- `.codex/agents/analyst.toml` — bounded investigation and LOOP-PROTECTION-001 added; Kimi retained.
- `.codex/agents/tester.toml` — runtime-neutral fresh-session wording, runtime model evidence and
  SMART REGRESSION TESTING added; route retained.
- `.codex/agents/po.toml` — superseded workflow reference updated; PO stays suspended.
- `.codex/agents/po.toml` model assignment untouched.
- `opencode.jsonc` — Developer route changed; comments updated; Senior Engineer referenced, not
  duplicated.
- `.dsh/agent-adapters.md` — role map, DSH limits and cross-harness handoff rewritten.
- `docs/CURRENT_STATE.md` — active workflow line updated; checkpoint and evidence untouched.
- `docs/CODEX_HANDOFF.md` — precedence note added; history preserved.
- `docs/archive/INDEX.md` — this archive indexed.

## Files created

- `.opencode/agents/senior-engineer.md` — GPT Senior Engineer / Integration Lead role contract
  (`mode: primary`, no hard-coded model).
- `docs/archive/WORKFLOW-003-MIGRATION-2026-12-10.md` — this archive.

## Validation performed (configuration only)

- TOML parse check for `.codex/config.toml` and every `.codex/agents/*.toml`.
- JSONC comment-stripped parse check for `opencode.jsonc`.
- Markdown frontmatter check for `.opencode/agents/senior-engineer.md`.
- Consistency sweep for leftover Kimi-only workflow wording, Tester-suspension wording and
  WORKFLOW-002 references in active files.
- Git status compared before/after: no application source, test or asset file modified.
- No Gradle, lint, build, APK, ADB or emulator operation was executed.

## Remaining runtime limitations

- DSH cannot run the GPT Senior Engineer and its provider allow-list was intentionally not modified.
- OpenCode's authenticated GPT model IDs were not verifiable from this shell; the user selects the
  model in OpenCode.
- OpenCode agent-file discovery (`.opencode/agents/*.md`) could not be exercised through the CLI in
  this sandbox, so the launch step is documented as a user-side check with a fallback.

## 2026-12-10 correction — final role hierarchy

This section supersedes the role assignment in **Active policy (WORKFLOW-003)** above. The historical
evidence of the migration itself is preserved unchanged.

| Role | Final route | Environment |
| --- | --- | --- |
| Human Project Owner — Berkay | product decisions and final approval | human |
| External Technical Director — ChatGPT | technical direction and escalation | external |
| Local Task Orchestrator | the session that owns the assigned task; not permanently DeepSeek | DSH or OpenCode CLI |
| Main Developer | `infron/moonshotai/kimi-k3.1-pro:free` | DSH |
| Maintenance Developer — small features, bug fixes, recovery | `opencode-go/deepseek-v4.1-flash` | DSH when authorized, otherwise OpenCode CLI |
| Senior Developer / Integration Lead — complex or security-critical work | GPT via the ChatGPT Plus OpenCode connection | OpenCode CLI only |
| Analyst — read-only architecture | `infron/moonshotai/kimi-k3.1-pro:free` | DSH |
| Independent Tester | `opencode-go/deepseek-v4.1-flash` | fresh OpenCode CLI session |
| Code Reviewer | GLM 5.3 via the actual available route | DSH |
| Product Owner | suspended | — |

Correction edits (no Android test, build, ADB, emulator or authentication change):

- `.codex/agents/developer.toml` — model restored to Kimi; role defined as Main Developer; hierarchy
  section added; SMART REGRESSION TESTING and LOOP-PROTECTION-001 retained.
- `.codex/agents/maintenance-developer.toml` — **created**: DeepSeek V4.1 Flash for small features, bug
  fixes, targeted corrections and recovery.
- `.opencode/agents/maintenance-developer.md` — **created**: matching OpenCode primary agent.
- `opencode.jsonc` — `developer` agent restored to the Kimi route; maintenance and senior agents
  referenced by their markdown files (single definition each).
- `.codex/config.toml`, `AGENTS.md`, `.codex/WORKFLOW.md`, `.dsh/agent-adapters.md`,
  `docs/CURRENT_STATE.md`, `docs/CODEX_HANDOFF.md` — hierarchy synchronized.
- `.opencode/agents/senior-engineer.md` — renamed Senior Developer / Integration Lead; hierarchy block
  added.
- `analyst.toml`, `tester.toml`, `po.toml` — unchanged by this correction (Kimi Analyst, DeepSeek
  Tester, PO suspended).

Validation after the correction: TOML parse 6/6 OK (config plus five agents), JSONC parse OK with
`developer` on the Kimi route, both OpenCode markdown agents carry `mode: primary` frontmatter, and no
`app/` file was modified.

Verified runtime evidence (2026-12-10): `opencode --standalone --log-level warn run --agent
senior-engineer --model openai/gpt-6.1-sol#high --auto --title "<title>" "<prompt>"` exited cleanly
and printed `senior-engineer · gpt-6.1-sol` with the model answer `OK`. This closes the earlier
"markdown agent discovery unverified" limitation and confirms `openai/gpt-6.1-sol` with variant
`high` as a working GPT route. No Android source, test, build, ADB or emulator operation was run.
## 2026-12-10 closure — Human Project Owner approval

- **External Technical Director decision:** runtime verification PASS, agent discovery PASS, model
  invocation PASS; the WORKFLOW-003 technical migration was accepted, with final closure pending
  Human Project Owner approval.
- **Human Project Owner — Berkay:** closure approved on 2026-12-10.
- **Status: WORKFLOW-003 CLOSED.** No new development package is open; the next task requires an
  explicit Owner instruction.
- **Runtime evidence retained:** the verified command and the `senior-engineer · gpt-6.1-sol` banner
  with the `OK` result remain in `.opencode/agents/senior-engineer.md` and in this archive
  (see "Verified runtime evidence" above).
- **Routing restriction retained:** the GPT Senior Developer / Integration Lead remains OpenCode CLI
  only; DSH provider allow-lists, authentication and credentials were not touched.
- **Not executed for this closure:** no Android source or test change, no Gradle task, build, lint,
  APK, ADB or emulator operation, and no new development task.
- **Deferred to later authorized development tasks:** real-task execution, tool-permission handling,
  long-running task stability and ChatGPT quota behavior.