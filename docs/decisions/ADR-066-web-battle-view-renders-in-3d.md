---
id: ADR-066
type: decision
status: inferred
links: [VIS-001, P-009, ADR-065, AN-030]
title: The web client renders battles in 3D with Three.js
author: agent
accepted-by: []
supersedes: [ADR-064]
---

# ADR-066: The web client renders battles in 3D with Three.js

## Context

The Swing client shows a battle in one 2D view from above. The [web client](ADR-065-web-client-beside-swing.md) should offer several views of a battle, including one from the side. Building a 2D renderer first and a 3D renderer later would mean two renderers for one battle state.

## Decision

Every battle view in the web client renders one 3D scene with [Three.js](https://threejs.org/). The view from above is a camera looking straight down on that scene and keeps today's overview. The view from the side and any later view are other cameras on the same scene. No separate 2D renderer is built for the web client.

Bots are animated, and the scene has lighting and shadows.

Three.js was chosen over Babylon.js after a [trial with the same recorded battle in both](../analysis/AN-030-3d-engine-for-the-battle-view.md). Both showed the battle. Three.js needed about a third of the download and less code, and speed did not separate them clearly. Babylon.js offers more built in, but the trial needed none of it.

The choice is made before a test on a low-end laptop. If Three.js cannot reach the frame rate set for such a laptop, this decision is taken up again.

## Consequences

Bots need animated 3D models, which costs modelling work that a 2D view did not. Rendering cost depends on the viewer's computer, so the view needs settings that lower the cost, such as turning shadows off. Tools that Three.js does not include have to be built or added when they are needed. The Swing client keeps its 2D view.
