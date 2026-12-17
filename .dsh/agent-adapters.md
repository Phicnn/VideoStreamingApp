# DSH agent adapters under WORKFLOW-003

`opencode.jsonc`, `.codex/agents/*.toml` and `.opencode/agents/senior-engineer.md` define the
project's role/model assignment. DSH discovers none of them automatically: this file maps the same
assignment into DSH `subagent` calls and records the real runtime limits. DSH cannot authorize a
provider that the active harness disallows, and a model declared in a config file is not proof that
the route is available.

Routing updated 2026-12-16: Infron is connected only to DSH and serves DeepSeek V4.1 Flash Free
(`infron/deepseek/deepseek-v4.1-flash-1017:free`, the model declared by the active DSH profile). Kimi
K3.1 Pro and GLM 5.3 are no longer available through Infron; OpenCode Go, Gemini, Google AI Pro and
Antigravity are inactive. OpenCode CLI is connected to ChatGPT Plus Account 1 and remains the only GPT
Senior Developer route. Codex App holds ChatGPT Plus Account 2 as an owner-controlled reserve.

## Role map

| Role | DSH reality | Route |
| --- | --- | --- |
| Human Project Owner — Berkay | human | product decisions, final approval |
| External Technical Director — ChatGPT | external, not a runtime agent | technical direction and escalation |
| Local Task Orchestrator | the session that owns the assigned task | `infron/deepseek/deepseek-v4.1-flash-1017:free`, High |
| Main Developer | `subagent`, with explicit provider/model | `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max |
| Maintenance Developer | `subagent`, with explicit provider/model | `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max |
| Recovery Developer | `subagent`, narrow correction only | `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max |
| Analyst | `subagent`, read-only | `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max |
| Independent Tester | NEW fresh DSH session per round | `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max; never `subagent_fork` |
| Code Reviewer | separate read-only session | GPT or DeepSeek, independent session |
| Device Validation | `subagent` | `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max |
| Senior Developer / Integration Lead | **not available in DSH** | GPT in a fresh OpenCode CLI session (`openai/gpt-6.1-sol#high`, Plus Account 1) |
| Reserve Senior Developer | **not available in DSH** | Owner-selected GPT in Codex App (Plus Account 2), owner-controlled |
| External Research Analyst | not a DSH route | Qwen 4 35B, external and research-only |
| PO | suspended | do not launch |

## Known DSH limits

- The active DSH profile declares exactly three Infron models: `deepseek/deepseek-v4.1-flash-1017:free`,
  `qwen/qwen3.8-27b:free` and `qwen/qwen4-35b-a3b-uncensored:free`. Kimi and GLM are absent, so those
  routes are BLOCKED in DSH — do not substitute another model silently.
- `list_subagent_models` reports the routes the current session may actually use; a successful listing
  shows a tool route exists, not that a child really ran on that provider. Record the child's actual
  provider/model evidence.
- OpenCode's ChatGPT-authenticated GPT models are not DSH providers. Do not install an OAuth/Codex
  bridge into DSH, do not modify DSH provider allow-lists and do not move credentials between runtimes.
- The user-visible label `DeepSeek V4.1 Flash 1017` maps to `deepseek/deepseek-v4.1-flash-1017:free`
  under the `infron` provider; the retired `opencode-go/deepseek-v4.1-flash` route must not be used.
- The filesystem is shared, but read-only is instructed rather than OS-enforced. Compare Git status
  before and after review roles and never override preexisting edits.

## Quota discipline (2026-12-16)

Infron reports 1,000 requests/day shared across all roles. Avoid unproductive loops, repeated reads of
unchanged files and unnecessary model calls; reserve capacity for independent QA, correction and device
validation. OpenCode Plus Account 1 may use its full available subscription quota. Codex App (Plus
Account 2) may consume at most 70% of the five-hour quota and must keep at least 30% available; the Owner
transfers prompts and reports manually and DSH cannot invoke or monitor it.

## Execution contract

1. Read `docs/CURRENT_STATE.md` for active restrictions. DATA-SAFETY-001 overrides historic approvals.
2. Nontrivial architecture can receive one scoped Analyst proposal; routine fixes do not.
3. Standard feature work goes to the Main Developer (DeepSeek V4.1 Flash); small features, bug fixes and
   recovery go to the Maintenance Developer (same model); complex, security-critical, integration-heavy
   or design-changing work goes to the GPT Senior Developer, which the user starts manually in OpenCode.
   Never run a second production writer on the same scope.
4. After each behavior change run the relevant targeted checks. Configuration- and docs-only work runs
   no Gradle, build or device check.
5. Tester checks use a fresh independent context and report real commands/evidence, including NOT RUN
   and BLOCKED. Review roles never edit production files. Corrections return to the implementation
   owner and require a new Tester round, capped at three.
6. No automatic PO. Root alone updates `docs/CURRENT_STATE.md`, the backlog and architecture docs.
7. SMART REGRESSION TESTING and LOOP-PROTECTION-001 apply to every DSH-side task.
## Cross-harness handoff

1. The active writing session finishes or pauses at a safe point.
2. Operational documentation is updated when necessary.
3. Existing changes are preserved; no Git rewrite and no cleanup.
4. The user opens the next runtime/session.
5. The new session reads `AGENTS.md`, `.codex/WORKFLOW.md` and `docs/CURRENT_STATE.md`, plus the
   assigned scope.
6. No transfer of the full historical conversation is required — only the compact handoff.

DSH never launches an external GPT session by itself; that requires explicit user authorization.

## What persists and what must not be inferred

- Role separation, concise handoffs, one root plus one active specialist, a fresh Tester per correction
  and real PASS/FAIL/BLOCKED reporting are preserved through prompts and tool calls.
- DSH does not auto-load TOML or markdown agent definitions. Put role, scope, exact target and
  prohibitions in each prompt.
- Do not run uninstall/clear/AVD-wipe, install on signature failure, start the Pixel AVD without
  approval, reset Git/user data, create fabricated sources or claim missing playback evidence.
- Keep Stremio and native Media3. Website navigation is no longer normal playback. CloudStream runtime
  remains deferred. The old-session/source-loss concern stays open.
- Root corrects docs and reports the exact provider/model in use, the tests actually executed and the
  reason any independent Tester/QA or device check was not run.