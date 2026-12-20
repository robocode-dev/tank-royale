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

A player should be able to watch a tank lose, form a theory about why, change its program and test that theory in another battle. Robocode 2 is the working name for the next generation of Robocode, building on Robocode Tank Royale. It aims to make that experiment easy to start in a browser and easy to repeat with code. Learners, teachers and competitors can work independently or invite an AI agent to help.

## What we have today

The [platform overview](../README.md) describes autonomous bots communicating over WebSockets. The [battle control investigation](analysis/AN-029-battle-api-and-hosted-bots.md) found that desktop users can select connected bots while the runner launches bot projects from folders. Moving an experiment between those environments raises a practical question about who owns each bot and who may stop it.

## Proposed direction

- **Web-first.** A newcomer can choose sample bots, watch a complete battle and understand the result in a browser before installing a development environment.
- **AI-first.** A player can delegate an experiment, inspect the settings and evidence behind an agent's explanation, and repeat it independently. The agent acts within the player's delegated permissions and follows the same competition rules.
- **API-first.** The same battle operations, results and failure information are available to interactive clients and automation. A tool can explain a failed launch without reading a screenshot or driving a desktop menu.
- **Independent play.** Players can still build and run bots locally without a hosted account, internet connection or AI provider. Existing bots and battle physics remain the compatibility baseline.

Success means a learner can recover from a failed launch, compare two strategies under the same conditions and explain what changed using battle evidence. A teacher can reproduce the setup without the original agent. Repetition need not produce identical scores.

## What remains open

The [current platform boundary](decisions/ADR-023-robocode-tank-royale-platform-scope.md) places alternative clients and servers outside this repository. A primary browser experience raises a question about official ownership. Hosted execution also needs evidence that competing programs can run safely and fairly. This direction promises neither a public hosting service nor a particular AI vendor.

AI-assisted development may change which languages are economical to maintain. Whether that outweighs migration and review costs is open for each component. The [Java reference for bot behaviour](decisions/ADR-004-java-reference-implementation.md) and [Swing reference client](decisions/ADR-021-java-swing-gui-reference-implementation.md) remain in force. The working name sets no release date or requirement to rewrite the engine.
