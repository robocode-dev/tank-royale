---
id: CH-139
type: change
status: open
links: [P-009, VIS-001, ADR-062, ADR-063]
title: Render Robocode 2 battles in 3D with a general-purpose engine
---

# Render Robocode 2 battles in 3D with a general-purpose engine

The maintainer asked in a Claude Code conversation on 2026-12-21 that Robocode 2 support several kinds of battle view, that everything be rendered in 3D including the view from above, that bots be animated and cast shadows, and that a battle can be watched from above as today and also from the side. The battle view should use a common 3D engine from the start instead of a 2D engine.

This change proceeds under the draft [Robocode 2 vision](../../docs/vision.md) and serves the [Robocode 2 battle plan](../../docs/plans/P-009-web-first-battles.md).

## What changes

1. **A decision record** states that every Robocode 2 battle view renders one 3D scene with a general-purpose web 3D engine, that the view from above and the view from the side are cameras on that scene, that bots are animated and cast shadows, and that no separate 2D renderer is built. The engine is named after a trial.
2. **The plan gains a milestone** that compares Babylon.js and Three.js on a recorded battle and ends in an accepted choice of engine. Offline browser play depends on it and is watched from above and from the side.

## Challenge

The assumption most likely to undermine this decision is that a 3D scene stays as readable and as fast as today's 2D view on the modest computers learners and schools use. A credible alternative is a 2D renderer as the main view with 3D as an optional extra. The cheapest test is the trial itself: a recorded battle with placeholder models, measured on a low-end laptop with shadows off. If the view from above cannot reach the recorded threshold there, the decision returns for revision before the browser client depends on it.

A battle view that met every criterion could still fail a learner if it looked good while making it hard to see which bot fired, what it hit and where its radar pointed. The trial therefore requires that a viewer can follow those from the view from above.

## Base and identity

The base is the accepted local `main` at `b02081875`. The change, decision and milestone identities were reserved through the Git allocator on `origin`.