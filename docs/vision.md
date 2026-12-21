---
id: VIS-001
type: vision
status: draft
links: []
title: Robocode 2
provenance: inferred
reversal-cost: low
---

# Robocode 2

A player should be able to watch a tank lose, form a theory about why, change its program and test that theory in another battle. Robocode 2 is the working name for the next generation of Robocode. It builds on what works in Robocode Tank Royale without being bound by it. It aims to make that experiment easy to start in a browser and easy to repeat with code. Learners, teachers and competitors can work independently or invite an AI agent to help.

## What we have today

The [platform overview](../README.md) describes autonomous bots communicating over WebSockets, a server that runs the battle and a desktop program that shows and controls it. The battle physics and the bot side of the protocol are proven by the bots people have written in four languages and by classic Robocode robots playing through the [Robocode API bridge](capabilities/CAP-025-classic-robots-through-the-bridge/README.md). The control side is weaker. The [battle control investigation](analysis/AN-029-battle-api-and-hosted-bots.md) found that desktop users select connected bots while the runner launches bot projects from folders, which leaves open who owns each bot and who may stop it. Watching a battle and controlling it are admitted with the same secret.

## Direction

- **Web only.** Every user interface runs in a browser. Robocode 2 has no desktop user interface. A newcomer can choose sample bots, watch a complete battle and understand the result before installing a development environment.
- **AI-first.** A player can delegate an experiment, inspect the settings and evidence behind an agent's explanation, and repeat it independently. The agent acts within the player's delegated permissions and follows the same competition rules.
- **API-first.** The same battle operations, results and failure information are available to the browser and to automation. A tool can explain a failed launch without reading a screenshot.
- **Independent play.** Players can still build and run bots on their own machine, on Windows, Linux and macOS, without a hosted account, internet connection or AI provider.
- **Reuse what works.** The battle physics and the bot-facing protocol are carried over because they work, which keeps existing Tank Royale bots and classic robots through the bridge in play. Compatibility with Tank Royale is a preference and no requirement. Where a carried-over part stands in the way, it may change, and the cost to existing bots is stated before it does.

Success means a learner can recover from a failed launch, compare two strategies under the same conditions and explain what changed using battle evidence. A teacher can reproduce the setup without the original agent. Repetition need not produce identical scores.

## Out of scope

Robocode 2 does not carry the Swing program forward and does not promise that every Tank Royale client, controller or recording keeps working. It promises neither a public hosting service nor a particular AI vendor.

## Relation to Tank Royale

The promise that [physics stay stable and released bots keep working](constraints/C-004-stable-physics-and-backward-compatibility.md) binds Tank Royale 1.x and is unchanged. The [accepted goal](goals/G-001-programming-game-for-learning-and-competition.md) makes the same promise without naming a generation. This vision reads it as Tank Royale's promise, and that reading is not yet confirmed. The [Swing reference client](decisions/ADR-021-java-swing-gui-reference-implementation.md) remains the client of Tank Royale 1.x. The [decision on the web as the only user interface](decisions/ADR-062-robocode-2-web-only-interface-and-reuse-by-choice.md) records how the two generations differ.

## What remains open

Whether the accepted goal's promise that bots people wrote keep working is revised or scoped to Tank Royale now that Robocode 2 treats compatibility as a preference is the maintainer's question. Where Robocode 2 lives is undecided. The [current platform boundary](decisions/ADR-023-robocode-tank-royale-platform-scope.md) places alternative clients and servers outside this repository, and a generation free to break with Tank Royale may need a home of its own to keep the promise to 1.x intact. Whether the Swing program in Tank Royale 1.x still receives new features is open. A browser cannot start bot programs on the player's machine or accept connections from them, so independent play with bots in every language needs a small local service. Whether an engine also runs in the browser, for bots in the page or bots that reach it through a relay, is open. Hosted execution needs evidence that competing programs can run safely and fairly. The working name sets no release date.
