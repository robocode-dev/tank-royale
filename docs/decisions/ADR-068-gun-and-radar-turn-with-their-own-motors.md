---
id: ADR-068
type: decision
status: inferred
links: [CAP-029, ADR-008, ADR-038, ADR-042]
title: The gun and radar turn with their own motors, also where Classic Robocode differs
author: agent
accepted-by: []
---

# ADR-068: The gun and radar turn with their own motors, also where Classic Robocode differs

## Context

The body carries the gun, and the gun carries the radar. A bot can make the gun independent of the body, and the radar independent of the body and of the gun. Tank Royale copied Classic Robocode's rules for this, including one that turns the radar against the body although the gun it follows stands still. It also differed from Classic Robocode at full speed, where being independent cost nothing.

## Decision

Each part has a motor with a highest turn rate. A part turns by what it is carried plus what its motor turns. Independence means that the motor also turns against the carrying part, and that this uses up what the motor can turn. A turn is taken away once: a radar that follows a gun which already compensates for the body does not compensate for the body again.

Where Classic Robocode breaks this principle, Tank Royale follows the principle. The bridge that runs classic robots reproduces Classic Robocode's behavior for them.

## Consequences

A bot author can work out every turn from one rule. The classic rules no longer decide how native bots turn, so a robot ported by hand from Classic Robocode can see a difference when its gun and radar are independent of the body and its radar follows the gun. The Bot APIs send more than the highest turn rate of the gun and radar, because the server decides how much of the request the motor needs after the compensation.
