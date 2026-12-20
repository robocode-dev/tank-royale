---
id: P-009
type: plan
status: draft
links: [G-001, UC-006, AN-029, ARCH-004, CAP-001, CAP-006, CAP-021]
title: Robocode 2 web-first battles and AI-first control
---

# Robocode 2 web-first battles and AI-first control

A learner opens a browser, chooses opponents, watches a battle, understands a failed launch and can repeat the setup from a terminal or an agent. The campaign serves [learning and competition with existing bots and physics](../goals/G-001-programming-game-for-learning-and-competition.md). Web-first means testing that journey in the browser first. Local offline play, existing bots and Swing remain part of the compatibility checks. The [draft vision](../vision.md) uses Robocode 2 as the working name for the next generation built on Robocode Tank Royale.

## Revision for the Robocode 2 vision

The revised draft tests agent access during the first browser trial and adds a language comparison before committing to the public API implementation. Follow [a bot author checking an agent’s explanation](../use-cases/UC-006-repeat-a-battle-with-an-agent.md) across the milestones. Keep the existing API and physics compatibility checks independent of the chosen implementation language.

The [platform scope decision](../decisions/ADR-023-robocode-tank-royale-platform-scope.md) places alternative implementations in separate repositories. Use external experiments under that boundary. Before adopting a replacement or moving a new reference client here, review ownership, support cost and any necessary changes to that decision. Keep the existing [official Bot API language policy](../decisions/ADR-045-official-bot-api-language-set.md) separate from the language used to implement a service.

## What would justify a second generation?

The [battle control analysis](../analysis/AN-029-battle-api-and-hosted-bots.md) found that Swing selects connected participants while Battle Runner launches folders and filters out earlier connections. The [Booter](../architecture/c4-views/booter-components.md) already discovers and launches local bots. Can it also manage remote participants without confusing permission to observe a battle with permission to terminate a process?

Compare extending Booter to coordinate a session with keeping it as a local launcher behind a separate session owner. For each, trace who resolves sources, builds code, starts bots, selects participants, controls the match and cleans up. Start with two trusted bots and a loopback browser page using the existing protocol. Exercise the risky ownership boundary before building a full web client. If web control requires a second engine or neither design can protect an independently connected bot, keep desktop control with a browser viewer as the fallback and revise the plan before continuing.

Use the experiment to compare an incremental adapter with a replacement control layer. Identify the specific incompatibility, migration work, coexistence period and rollback path that would justify a breaking change. A second generation remains an option. No release number, rewrite, retirement of Swing or change to physics is authorized here. Record consequential architecture choices through separate reviewed changes before relying on them.

## Milestones

| ID | Milestone | Depends on | Exit criterion | Status | Evidence |
|---|---|---|---|---|---|
| M-045 | 1. Test participant ownership in a browser | None | A reproducible trial compares both ownership designs using the same launch and cancellation trace. Select an existing bot and a session-launched bot, then cancel during startup and during play. Use a scripted agent caller alongside the page and verify that read access cannot cancel a battle. Record which processes survive, whether duplicates occur, and who can stop each bot. Document protocol gaps, compatibility costs and a proceed or revise recommendation. Further delivery requires an accepted direction that preserves the independent process and cleans up the owned one. | todo | Pending |
| M-051 | 2. Compare implementation languages for the same task | M-045 | Compare a JVM baseline and one justified alternative on the same session control task, including a failure and a follow-up repair. Publish reproducible fixtures, toolchains, AI assistance used, compatibility results, startup time, memory, review effort and packaging costs. Identify which findings apply to the client, coordinator or engine. Retain the baseline where no gain justifies migration. Record a recommendation and unresolved trade-offs before choosing a stack. | todo | Pending |
| M-046 | 3. Share battle control with a local CLI | M-051 | Document a public battle API. Run the same offline setup through an embedded caller and a one-shot CLI. Check participant identities, result schema, progress, structured failures, exit status and cleanup on interruption. Demonstrate that existing Swing play, replay and stepping still work and record where Swing can reuse control. Run existing bot and physics compatibility checks. | todo | Pending |
| M-047 | 4. Play and recover in a browser | M-046 | From a fresh browser without a desktop client, start a trusted sample battle on a remote service, observe turns, pause, reconnect and retrieve the final result. Show that an observer cannot control it. Have a learner identify a broken bot from the displayed error, correct the selection and finish a rematch without operator help. Verify session expiry and cleanup. | todo | Pending |
| M-048 | 5. Repeat the browser setup through automation | M-047 | Export the setup and repeat it through the CLI and an MCP tool using the shared API. Compare participants, settings and final result fields across clients. Demonstrate denied control for an unauthorized caller and cancellation by the owner. Have an agent compare a revised bot with its baseline, cite the result evidence and distinguish observation from hypothesis. Verify that a person can repeat the setup without the agent and recover from a failed launch. | todo | Pending |
| M-049 | 6. Evaluate isolated execution with a Rumble opponent | M-047 | Record a threat model and test a disposable build and separate participant runtimes with controlled fixtures. Verify denied access to host secrets, opponents and unrelated networks, resource and time limits, cleanup on failure and the effect on turn timing. Require an accepted isolation assessment before running third-party code. Resolve an eligible pinned Rumble entry, reject a changed tree before build and finish an unranked match without ranked submission. | todo | Pending |
| M-050 | 7. Run authorized GitHub projects | M-049 | Resolve a public repository and subdirectory to a commit and reproduce the selection after its branch moves. Then run a consented private fixture through repository-scoped read access. Verify revocation blocks new runs including cached copies, credentials stay out of build and runtime, and another user cannot retrieve private output. Demonstrate deletion under the documented retention rules and report unsupported build layouts to the player. | todo | Pending |

## How to judge progress

A scripted demo could satisfy the technical checks while leaving a learner dependent on an administrator to interpret a bot failure. Capture the learner's recovery steps and any assistance in the browser trial. Compare setup and results structurally across runs because identical scores are not guaranteed. Keep the automation and isolated execution work independent once browser play works. If containment, timing fairness or private access controls cannot be demonstrated, stop the affected work at controlled fixtures and return for a plan revision. A successful demonstration alone does not authorize public hosting.
