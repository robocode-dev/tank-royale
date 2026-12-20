---
id: AN-029
type: analysis
status: active
links: [CAP-001, CAP-014, CAP-016, CAP-021, CAP-024, ARCH-002]
title: Sharing battle control across clients and running bots from Rumble or GitHub
---

# Sharing battle control across clients and running bots from Rumble or GitHub

Can a CLI, agents, Swing and a web client share battle control when a local runner, a hosting service or another player might own the bots?

The maintainer preparing a future battle API plan can use this investigation to separate two questions. Who can select and control the participants in a match? Who has permission to fetch, build, launch and terminate each bot? The first question already arises on the desktop. Hosting adds the second even for a single match.

## Evidence boundary

Prepared environment, Windows PowerShell with Git and Cliewen in an existing checkout at `e16e98794c4fb252c917c387bd8605535aff3537`. The spike traced three call paths against the [component overview](../architecture/c4-views/container.md) and compared them with the external documentation below. It verified source relationships only. No battles, builds, GitHub installations, container isolation or remote clients were exercised. All prospective steps are inputs to planning. No service, public contract or deployment model has been adopted.

## Where the paths meet and diverge

| Entry point | Observed behaviour | Implication |
|---|---|---|
| [Battle Runner](../../runner/src/main/kotlin/dev/robocode/tankroyale/runner/BattleRunner.kt) | The blocking and asynchronous entry points take a setup and a list of [bot paths](../../runner/src/main/kotlin/dev/robocode/tankroyale/runner/BotEntry.kt). One runner guards against overlapping battles. Even with an external server it snapshots existing bot addresses, boots paths and matches arrivals. | A remote server URL alone cannot move bot execution to that server. A trusted local CLI can already run one battle and return results. |
| [Swing client](../../gui/src/main/kotlin/dev/robocode/tankroyale/gui/client/Client.kt) | The client selects participants by address, switches players, supports replay and retains output by round and turn. The [runner handle](../../runner/src/main/kotlin/dev/robocode/tankroyale/runner/BattleHandle.kt) also exposes pause, resume, stepping, debugging, events and results. | Compare live control separately from playback, console history and process ownership before migrating Swing. The [GUI CLI](../../gui-cli/README.md) drives widgets, so it remains useful for UI tests. |
| [Rumble host](../../lib/rumble/src/main/kotlin/dev/robocode/tankroyale/rumble/WorkerHost.kt) and [worker engine](../../rumble/src/main/kotlin/dev/robocode/tankroyale/rumble/worker/RunnerEngine.kt) | A host supervises a child process with a [prepared environment](../../lib/rumble/src/main/kotlin/dev/robocode/tankroyale/rumble/WorkerEnvironment.kt). The [worker protocol](../capabilities/CAP-021-rumble-battle-worker/criteria.md) describes versioned line messages. The engine converts job folders into runner entries and runs the battle. | Reuse the experience with cancellation, boot progress and failure reporting. A worker sharing a machine with its bots provides no demonstrated tenant isolation. Keep ranked submission separate from experimental results. |

Consider a player who connects bot A before a hosted bot B starts. Swing can name both addresses once connected. The runner's launch path treats A as pre-existing. Passing both names to the launcher could start a duplicate A. A useful experiment would reserve B for this session, select A explicitly with permission, and check that cancelling the match reaps B while leaving A's process alone. A name match alone cannot establish who launched a participant.

## What could be shared

A candidate common interface would expose setup, participant selection, live controls, progress and terminal results. Compare the same two-bot scenario through a local JVM call and a CLI returning structured output. An MCP adapter could invoke the same operations with the caller's permissions. A coding agent could use the CLI directly. Neither would need to drive Swing or consume every tick.

For a web client, first compare the existing [controller and observer messages](../architecture/models/message-schema/README.md) with the operations a browser needs. A remote session owner could retain the live handle, authorize control separately from observation and expose a recording after completion. A short-lived CLI process cannot retain that handle across invocations. Test disconnect, reconnect, cancellation and result expiry before choosing a remote transport. Keep the rendering loop and the bot protocol independent of any agent integration.

## From a reference to a runnable bot

| Source | Candidate resolution | Missing evidence |
|---|---|---|
| Trusted local directory | Pass a known project folder to the current runner. | Which diagnostics should the CLI preserve on launch failure? |
| Rumble catalog | Resolve the catalog revision and entry. [BotFetcher](../../lib/rumble/src/main/kotlin/dev/robocode/tankroyale/rumble/BotFetcher.kt) already stages selected sources and checks the directory tree hash against the catalog before placement. | Check the selected bot's license, runtime and build needs. Matching bytes establish provenance relative to the catalog. They establish no safety guarantee. |
| Public GitHub repository | Resolve owner, repository, ref and project subdirectory to a specific commit and source tree. Start with one supported project layout and a pinned toolchain. | Test multiple bots in one repository, a moving branch and missing dependencies. A repository URL alone gives no reliable build recipe. |
| Private GitHub repository | A separate fetch service could use a [GitHub App installation token](https://docs.github.com/en/apps/creating-github-apps/authenticating-with-a-github-app/generating-an-installation-access-token-for-a-github-app) restricted to the selected repository with read access to contents. Stage only authorized source for the job. | Verify revocation, per-user access, deletion, log redaction and cache separation. Test that build and execution receive no installation credentials. A link alone grants no access. |

For diagnosis, record the resolved revision, project path, source digest, build inputs, runtime image digest, resulting artifact digest, engine behaviour version and battle setup. These identify what ran. They do not prove deterministic builds or identical battle outcomes. Private metadata, logs, recordings and artifacts also need an access and retention policy.

## Hosting experiment and limits

Treat building as the first execution of untrusted code. A repository can run code through build scripts or dependency installation before a bot connects. Compare a disposable build environment with a separate runtime per participant. The trusted coordinator could pass a prepared artifact to each runtime, keep controller credentials outside it, and permit communication only with the intended battle endpoint. Evaluate controlled dependency fetching separately from runtime networking.

A single container holding the server and sample bots could demonstrate packaging. It would leave bots sharing the same environment and would fail to demonstrate isolation from opponents. [Docker documents that resource limits are absent by default](https://docs.docker.com/engine/containers/resource_constraints/). Before accepting third-party submissions, evaluate isolation against the host threat model, including stronger sandbox or VM boundaries, and test CPU, memory, process, storage, output and wall-time limits. Check cleanup after a crash or cancellation and whether resource contention changes turn timeouts. Neither a successful sample battle nor a hash check answers these questions.

## Questions for a future plan

Each row gives a possible stopping point and evidence that would inform the next investment. These are exploratory options, with no scheduled milestones.

| Investigation | Evidence to bring back |
|---|---|
| Local battle API and CLI | Run two trusted sample bots through both entry points. Compare participant identities, result fields, launch errors, cancellation and cleanup. Avoid assuming identical scores across separate runs. |
| Shared control and agent access | Exercise one connected and one launched participant. Compare Swing and runner event order and ownership. Try a CLI agent and an MCP adapter against the same operations. |
| Remote session and web viewer | Disconnect the initiating client, reconnect an observer, refuse unauthorized control and retrieve the final result. Identify any missing protocol operations before adding endpoints. |
| Isolated execution and Rumble import | Use controlled fixtures first. Demonstrate isolation, limits and cleanup, then resolve one eligible catalog entry and reject a mismatched tree before building. Keep results out of ranked queues. |
| Public and private GitHub imports | Rebuild a pinned public fixture after the branch moves. With an authorized private fixture, demonstrate denied access after revocation and no cross-user artifact or log exposure. |

The smallest useful planning input is the mixed-ownership experiment alongside the local CLI comparison. It tests whether the existing runner can serve as the common interface or whether clients need a separate live session abstraction. A wholesale Swing rewrite and a hosted GitHub build service would both obscure that answer by changing several variables at once.
