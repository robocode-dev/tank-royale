---
id: ADR-062
type: decision
status: inferred
links: [VIS-001, P-009, ADR-021, ADR-023, C-004, CAP-006, CAP-025]
title: Robocode 2 has a web-only user interface and reuses Tank Royale by choice
author: agent
accepted-by: []
---

# ADR-062: Robocode 2 has a web-only user interface and reuses Tank Royale by choice

## Context

Tank Royale 1.x promises that [physics stay stable and released bots keep working](../constraints/C-004-stable-physics-and-backward-compatibility.md), and its [reference client is a Java Swing program](ADR-021-java-swing-gui-reference-implementation.md). The [vision for Robocode 2](../vision.md) wants a battle to start in a browser and be repeatable through an API and an agent. Holding the next generation to every Tank Royale contract would keep two user interfaces alive for a solo maintainer and would keep a control protocol in which watching and controlling a battle are admitted with the same secret.

The maintainer stated the direction recorded here in a Claude Code conversation on 2026-12-20 and 2026-12-21. This record is agent-authored and stays `inferred` until the maintainer signs it.

## Decision

Every user interface of Robocode 2 runs in a web browser. Robocode 2 has no Java AWT or Swing user interface.

Robocode 2 reuses parts of Tank Royale because they work, not because it must. The battle physics and the bot-facing side of the [WebSocket protocol](../capabilities/CAP-006-protocol/README.md) are carried over as the starting point, so that existing bots and classic robots through the [Robocode API bridge](../capabilities/CAP-025-classic-robots-through-the-bridge/README.md) can play unchanged. That is a preference. A carried-over part may change when it stands in the way, after the cost to existing bots and to the bridge has been stated. The control and observation side, clients, packaging and hosting carry no compatibility obligation.

Tank Royale 1.x keeps its promise and its Swing reference client. This decision does not retire the Swing program, set a release, choose a repository or authorize a rewrite of the engine.

## Consequences

Work on Robocode 2 does not add to or depend on the Swing program. A browser cannot start bot programs on a player's machine, so local play needs a local service or an engine that runs in the browser. Features people rely on in the desktop program have to be offered in the browser before Robocode 2 can replace it for them. Where Robocode 2 lives has to be settled so that changes made for it cannot break the promise to Tank Royale 1.x, which the [platform scope decision](ADR-023-robocode-tank-royale-platform-scope.md) already points toward by placing alternative implementations outside this repository.
