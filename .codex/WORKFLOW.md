# WORKFLOW-003 — Multi-Model Engineering & Targeted Android Testing

**Status: CLOSED — 2026-12-10.** Human Project Owner (Berkay) approved closure after the External
Technical Director accepted the runtime verification (agent discovery, model invocation and the
`senior-engineer · gpt-6.1-sol` result). No new development starts under WORKFLOW-003; a later
explicit task or a new workflow revision is required. The GPT Senior Developer route stays
restricted to OpenCode CLI. These rules remain the standing reference for that future work.

The session that owns the assigned task is the only **Local Task Orchestrator**; it is not
permanently bound to a model or runtime. `opencode.jsonc` supplies the OpenCode model mapping;
`.codex/agents/*.toml` mirrors the role contracts and `.opencode/agents/*.md` defines the external
OpenCode primary agents. Agent IDs and model IDs are facts from the installed providers/runtime, not
editorial labels.

Hierarchy: **Human Project Owner — Berkay** (product decisions, final approval), **External Technical
Director — ChatGPT** (external technical direction/escalation), **Local Task Orchestrator** (the
assigned task session), then the specialist roles below.

## Execution environments

- **DeepSeek Harness (DSH)** is the primary working harness and the only Infron route: Local Task
  Orchestrator, Main Developer, Maintenance Developer, Recovery Developer, Analyst, Independent Tester,
  Device Validation and the Code Review session all run here on DeepSeek V4.1 Flash Free.
- **OpenCode CLI** is a separate execution environment over the same repository, connected to ChatGPT
  Plus Account 1. It hosts the GPT Senior Developer / Integration Lead (`senior-engineer`) and the
  external Maintenance Developer primary agent. Both runtimes read the same `AGENTS.md`,
  `.codex/WORKFLOW.md`, `docs/CURRENT_STATE.md` and project state.
- **Codex App** holds ChatGPT Plus Account 2 as an owner-controlled reserve route. The Owner transfers
  prompts and reports manually; DSH cannot invoke or monitor it.
- Do not connect Infron to OpenCode, do not bridge OpenCode's authenticated GPT models into DSH, do not
  modify a provider allow-list or credential store, and do not copy credentials between runtimes.
- A declaration in TOML/JSONC does not prove availability. Report the missing route; never silently
  substitute another model.

## Active model assignment (updated 2026-12-16)

| Work | Provider / exact model ID | Environment | Reasoning |
| --- | --- | --- | --- |
| Local Task Orchestrator | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron | High |
| Main Developer | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron | Max |
| Maintenance Developer (small features, bug fixes, recovery) | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron | Max |
| Recovery Developer (narrow correction after a confirmed finding) | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron | Max |
| Senior Developer / Integration Lead (complex, security-critical) | `openai/gpt-6.1-sol#high` | OpenCode CLI / Plus Account 1 | High |
| Reserve Senior Developer | Owner-selected GPT | Codex App / Plus Account 2 | Owner-controlled |
| Analyst (read-only architecture) | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron, read-only | Max |
| Independent Tester | `infron/deepseek/deepseek-v4.1-flash-1017:free` | fresh DSH session | Max |
| Code Reviewer | GPT or DeepSeek, independent read-only session | separate session | — |
| Device Validation | `infron/deepseek/deepseek-v4.1-flash-1017:free` | DSH / Infron | Max |
| External Research Analyst | Qwen 4 35B | external, research-only | — |
| Product Owner | suspended | — | — |

The DSH model ID is the one declared by the active profile
(`infron/deepseek/deepseek-v4.1-flash-1017:free`); the older `opencode-go/deepseek-v4.1-flash` route is
no longer an active provider. Never hard-code an unverified GPT model ID beyond the confirmed
`openai/gpt-6.1-sol` route; the Owner selects the model in OpenCode.

## Inactive routes (2026-12-16)

Kimi K3.1 Pro and GLM 5.3 (no longer available through Infron), OpenCode Go, Gemini, Google AI Pro and
Antigravity are **inactive**. Do not assign, invoke or fall back to them. A model ID that still appears
in a config file or a `models` listing is not proof of availability.

## Quota constraints (2026-12-16)

- **Infron:** 1,000 requests/day shared across all roles. Avoid unproductive loops, repeated reads and
  unnecessary model calls; reserve capacity for independent QA, correction and device validation. Do not
  assume per-model quotas are separate unless confirmed.
- **OpenCode — ChatGPT Plus Account 1:** full available subscription quota may be used; this is the
  primary GPT Senior Developer route.
- **Codex App — ChatGPT Plus Account 2:** at most 70% of the five-hour quota consumed, with at least
  30% kept available. Check remaining quota before starting, stop at or before the limit, and ask the
  Owner when quota cannot be verified. Owner-controlled reserve, never an automatic fallback. It may be
  used for independent read-only Code Review and for owner-authorized critical development or recovery.
## Development flow

1. **Orchestrator:** read `docs/CURRENT_STATE.md`, fix the exact scope and preserve existing work.
   Configuration- and docs-only tasks stay at root.
2. **Analyst (only when needed):** nontrivial design, unclear contracts or risk. Routine reads and
   small known corrections do not justify an Analyst round.
3. **Assign the implementation owner:** standard feature work → Main Developer (DeepSeek V4.1 Flash); small
   features, bug fixes and recovery → Maintenance Developer (DeepSeek V4.1 Flash); complex,
   security-sensitive, integration-heavy or design-changing work → GPT Senior Developer / Integration
   Lead in a fresh OpenCode session that the user launches.
4. **Implementation:** the assigned owner makes the smallest complete change and runs preliminary
   targeted verification.
5. **Independent verification:** a fresh Tester checks the relevant changed behavior.
6. Concrete defects return to the assigned implementation owner — not automatically to the Main Developer.
7. **Each correction round** gets a new independent Tester session; an unchanged-code evidence
   cycle may continue the same Tester.
8. Build/device verification only where the affected area requires it.
9. **Orchestrator** records the actual commands, evidence and any NOT RUN/BLOCKED result.
10. Stop after the requested scope.

No mandatory Analyst, Reviewer or PO round for every task, and only one production writer at a
time.

## Reasoning policy (updated 2026-12-16)

DeepSeek V4.1 Flash reasoning levels are runtime-verified as `low`, `high` and `max` on the Infron DSH
route.

| Role | Reasoning |
| --- | --- |
| Local Task Orchestrator / Main Progress | High |
| Main Developer | Max |
| Maintenance Developer | Max |
| Recovery Developer | Max |
| Independent Tester | Max |
| Device Validation | Max |
| Analyst | Max (read-only) |

Do not silently downgrade an unsupported level: verify the actual route first and report the limitation.
Requested reasoning must not be reported as a verified runtime capability unless it was independently
confirmed. The GPT Senior Developer stays `openai/gpt-6.1-sol#high` through the existing
`senior-engineer` OpenCode CLI route.
## Code Review session policy (updated 2026-12-16)

The Code Reviewer runs in a separate, strictly read-only session, independent of Main Progress and the
developer sessions, reviewing the actual implementation and evidence without automatic source
corrections. The reviewer is GPT or DeepSeek depending on availability and risk: prefer a separate
DeepSeek review for a GPT-developed package and a separate GPT review for a high-risk DeepSeek package
when that route is available; a separate DeepSeek review session is acceptable when a GPT review is
unnecessary or unavailable and the approved risk-based review requirements are satisfied. The Human
Project Owner submits the review request directly to that session. A Main Progress subagent is not a
substitute; when one is used for supporting evidence, reports must say so and the independent review
verdict remains required. GLM 5.3 is inactive and must not be used.
## SMART REGRESSION TESTING

Before testing: identify the actually modified files, map the affected behavior, list direct and
indirect dependents and pick the smallest sufficient regression set. After implementation run the
relevant new and existing targeted tests, including negative, boundary and security cases, and keep
earlier passing evidence for untouched areas. After corrections rerun only the affected tests,
recheck the confirmed defects and add newly impacted regressions.

Do not automatically rerun the historical 186-test matrix, the 1175-test full suite, all historical
TV scenarios, previously successful builds or unaffected pinned-TLS/security checks. When a shared
security, network, playback or data contract changes, include every materially impacted consumer.
Full suite, lint and Release are not routine checks; configuration- and documentation-only changes
need no Gradle task, build, APK install or ADB operation. Optimization never weakens assertions,
hides failures or omits a mandatory affected validation.

## LOOP-PROTECTION-001

After two consecutive failed attempts at the same error: stop repeating the approach, read the
actual current source, the real failure output and the relevant diff, reassess the root cause, and
continue only with a materially different, evidence-based correction; otherwise report the blocker.
No uncontrolled tool-call repetition, repeated speculative corrections, broad multi-line regex
rewrites of source files, repeated builds without relevant changes, unnecessary context
accumulation, invented progress or continuing an obviously degraded session. Preserve the work and
leave a compact recovery handoff. Three unsuccessful independent-QA rounds remain the stop boundary.

## Validation boundaries

- A successful build, static inspection or configuration load is not a behavior/playtest PASS.
  Unavailable models, routes or devices remain **NOT RUN/BLOCKED**.
- Tests run by the implementation model are not independent DeepSeek QA.
- A route in configuration does not prove delegation happened; check the actual runtime/child
  provider/model evidence and report unavailable providers without silent fallback.
- Do not spawn idle roles, start duplicated media/resolver engines or fabricate records to claim an
  end-to-end success.
- Reviewer findings need evidence: file/symbol, severity, why it matters and the minimum correction.

## Mandatory data and worktree safeguards

- DATA-SAFETY-001 and TV-DATA-BASELINE stay active: never uninstall the app, clear storage, wipe an
  AVD, change the Application ID/signing configuration, reset/repair user data automatically or
  start the Pixel AVD without explicit approval. Install only over the existing app; stop on
  install/signature errors.
- Preserve all existing uncommitted changes. No destructive Git operation, commit/push, upgrade of
  the Kotlin/Gradle/SDK/Media3 stack, dependency addition or unrelated refactor without permission.
- Keep Stremio and native Media3. BESWatch's normal flow is TMDb → native playback, not WebView/site
  browsing; CloudStream runtime remains deferred. Retain the old-session/source-loss concern as open.

## Handoffs and finish

Use a compact `status | files | criteria_or_findings | tests | risks | next_action` handoff; give the
next owner only task-relevant context, so no full conversation transfer is required. Root alone
updates operational documentation. Stop when the requested targeted checks are done and keep missing
proof explicit rather than spending rounds repeating blockers.