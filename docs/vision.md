---
id: VIS-001
type: vision
status: draft
links: []
title: Tank Royale in the browser and on the command line
provenance: inferred
reversal-cost: low
---

# Tank Royale in the browser and on the command line

A player should be able to watch a tank lose, form a theory about why, change its program and test that theory in another battle. Tank Royale aims to make that experiment easy to start in a browser and easy to repeat with code. Learners, teachers and competitors can work independently or invite an AI agent to help.

## What we have today

The [platform overview](../README.md) describes autonomous bots communicating over WebSockets, a server that runs the battle and a desktop program that shows and controls it. The protocol lets anyone write another user interface. The physics and the bot side of the protocol are proven by the bots people have written in four languages and by classic Robocode robots playing through the [Robocode API bridge](capabilities/CAP-025-classic-robots-through-the-bridge/README.md). The desktop program shows battles in one 2D view, and an agent has no command line made for running a battle.

## Direction

- **A web client with the same rights as Swing.** An [official web client](decisions/ADR-065-web-client-beside-swing.md) connects to a local or remote server just as the Swing client does. It starts as a battle view and grows until it covers what the Swing client does, or more. It is arranged around what players want to do: play, watch, understand, look after their bots and take part in the Rumble.
- **Battles worth watching.** The [battle view is rendered in 3D](decisions/ADR-066-web-battle-view-renders-in-3d.md), with animated bots and shadows, and players switch between views from above and from the side.
- **Battles worth studying.** A player can move back and forth in a battle and see the bot's console, events and debug graphics for the same turn.
- **Usable by agents and scripts.** The browser and the command line share the [same battle operations](decisions/ADR-067-local-service-owns-battles-for-browser-and-command-line.md), results and failure information. An agent acts within the player's permissions and follows the same competition rules.
- **Independent play.** Players build and run bots on their own machine, on Windows, Linux and macOS, without a hosted account, internet connection or AI provider.
- **Bots keep working.** The promise that [physics stay stable and released bots keep working](constraints/C-004-stable-physics-and-backward-compatibility.md) is unchanged.

Success means a learner can recover from a failed launch, compare two strategies under the same conditions and explain what changed using battle evidence. A teacher can reproduce the setup without the original agent. Repetition need not produce identical scores.

## Out of scope

There is no separate Robocode 2 product. The vision promises neither a public hosting service nor a particular AI vendor, and it does not call for rewriting the server.

## What remains open

The Swing client remains supported, and whether it still receives new features is open. Its future is decided from what players use once the web client can replace it for them. Hosted execution of other people's bots needs evidence that competing programs can run safely and fairly.
