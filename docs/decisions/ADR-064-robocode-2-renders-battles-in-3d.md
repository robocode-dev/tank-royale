---
id: ADR-064
type: decision
status: inferred
links: [VIS-001, P-009, ADR-062, ADR-063]
title: Robocode 2 renders battles in 3D with a general-purpose engine
author: agent
accepted-by: []
---

# ADR-064: Robocode 2 renders battles in 3D with a general-purpose engine

## Context

Tank Royale shows a battle in one 2D view from above. Robocode 2 has [only web user interfaces](ADR-062-robocode-2-web-only-interface-and-reuse-by-choice.md) and should offer several views of a battle, including one from the side. Building a 2D renderer first and a 3D renderer later would mean two renderers for one battle state.

## Decision

Every Robocode 2 battle view renders one 3D scene with a general-purpose web 3D engine. The view from above is a camera looking straight down on that scene and keeps today's overview. The view from the side and any later view are other cameras on the same scene. No separate 2D renderer is built.

Bots are animated, and the scene has lighting and shadows.

The engine is named after a trial that compares candidates on a recorded battle. Until then this decision fixes the approach and not the library. How the view moves between turns, how a bot's chosen colours and debug graphics appear, and how the view stays usable on modest computers are requirements of that trial, not part of this decision.

## Consequences

Bots need animated 3D models, which costs modelling work that a 2D view did not. Rendering cost depends on the viewer's computer, so performance on modest hardware is part of choosing the engine.