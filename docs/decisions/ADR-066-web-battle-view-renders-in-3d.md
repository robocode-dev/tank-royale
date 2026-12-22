---
id: ADR-066
type: decision
status: inferred
links: [VIS-001, P-009, ADR-065]
title: The web client renders battles in 3D with a general-purpose engine
author: agent
accepted-by: []
supersedes: [ADR-064]
---

# ADR-066: The web client renders battles in 3D with a general-purpose engine

## Context

The Swing client shows a battle in one 2D view from above. The [web client](ADR-065-web-client-beside-swing.md) should offer several views of a battle, including one from the side. Building a 2D renderer first and a 3D renderer later would mean two renderers for one battle state.

## Decision

Every battle view in the web client renders one 3D scene with a general-purpose web 3D engine. The view from above is a camera looking straight down on that scene and keeps today's overview. The view from the side and any later view are other cameras on the same scene. No separate 2D renderer is built for the web client.

Bots are animated, and the scene has lighting and shadows.

The engine is named after a trial that compares candidates on a recorded battle. Until then this decision fixes the approach and not the library. How the view moves between turns, how a bot's chosen colours and debug graphics appear, and how the view stays usable on modest computers are requirements of that trial, not part of this decision.

## Consequences

Bots need animated 3D models, which costs modelling work that a 2D view did not. Rendering cost depends on the viewer's computer, so performance on modest hardware is part of choosing the engine. The Swing client keeps its 2D view.
