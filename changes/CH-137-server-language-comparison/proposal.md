---
id: CH-137
type: change
status: open
links: [P-009, VIS-001, ADR-062]
title: Compare a Kotlin server with a TypeScript server in the Robocode 2 plan
---

# Compare a Kotlin server with a TypeScript server in the Robocode 2 plan

This change revises the third milestone of the draft [Robocode 2 battle plan](../../docs/plans/P-009-web-first-battles.md) and two sentences that state the same assumption, one in the plan and one in the [draft vision](../../docs/vision.md), under which the change proceeds. It changes text only.

## What changes and why

The third milestone compares the engine on the JVM with the same engine in the browser and treats an engine in the browser as the aim. A browser page cannot accept connections, so an engine there can only play bots that run in the page, which in practice means TypeScript bots, or bots elsewhere that reach it through a relay both sides connect to. That makes the engine in the browser a side benefit and leaves the real choice open: keep the Kotlin server that works, or rewrite the server in TypeScript for Node and gain one language across server, browser client and tools.

1. **The third milestone compares the Kotlin server with a TypeScript server** on the same recorded battles, turn by turn, and on what decides the choice: the languages and toolchains a solo maintainer keeps, the steps a newcomer needs before a first battle, and the cost of keeping rules identical in two engines while Tank Royale 1.x is maintained. Whether the TypeScript engine also runs in a browser page is recorded as a side result.
2. **The plan's risk section and the vision's open questions** no longer present a local service and an engine in the browser as equal alternatives. Local play with bots in every language needs a local service that starts them.
3. **The vision no longer calls the Rumble work in the Swing program unfinished.** Every milestone of the Rumble participation plan is done, so the sentence was inaccurate.

The maintainer asked for the first two in a Claude Code conversation on 2026-12-21. The third repairs an inaccuracy the previous change's review reported.

## Challenge

The assumption most likely to undermine the revised milestone is that a slice of the engine large enough to finish a battle is small enough to write twice as an experiment. If it is not, the comparison becomes the rewrite it was meant to judge. A credible alternative is to decide without an experiment, on maintenance cost alone. The cheapest test is to port the turn step for movement and collisions first and compare it against recorded turns before anything else. If that alone shows state differences that cannot be closed, the Kotlin server stays and the milestone ends there.

A comparison that met its criterion could still fail the maintainer if it measured speed and memory while the real cost, keeping two engines in step for as long as Tank Royale 1.x lives, went unstated. The milestone therefore requires that expected overlap to be recorded before the first measurement.

## Base and identity

The base is the accepted local `main` at `db0f46c10`. The change identity was reserved through the Git allocator on `origin`.