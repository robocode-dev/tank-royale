---
id: CH-138
type: change
status: open
links: [P-009, VIS-001, ADR-062, ADR-023, ADR-021]
title: Robocode 2 lives in its own repository
---

# Robocode 2 lives in its own repository

The maintainer decided in a Claude Code conversation on 2026-12-21 that Robocode 2 lives in its own repository and that only Robocode 2 is limited to web user interfaces. Tank Royale 1.x keeps its Swing program, with no change in 1.x. The vision, plan and decisions about Robocode 2 stay in this repository until the new repository exists and then move there, and this repository's vision is rewritten to describe Tank Royale 1.x at that point. The repository's name is decided when it is created.

This change proceeds under the draft [Robocode 2 vision](../../docs/vision.md) and serves the first milestone of the [Robocode 2 battle plan](../../docs/plans/P-009-web-first-battles.md), which asks where Robocode 2 lives and what it carries over.

## What changes

1. **A decision record** states that Robocode 2 lives in its own repository, that this repository keeps Tank Royale 1.x with its Swing reference client, and that the Robocode 2 planning documents move when the new repository exists. It confirms that the [platform scope decision](../../docs/decisions/ADR-023-robocode-tank-royale-platform-scope.md), which places alternative implementations outside this repository, stands unchanged.
2. **The vision** no longer lists where Robocode 2 lives as undecided.
3. **The plan** states the decision where it explains what is carried over, and records progress on its first milestone. The milestone stays unfinished because its exit also requires the repository's name, owner and expected support cost.

## Challenge

The assumption most likely to undermine this decision is that the Robocode 2 work can stay out of this repository while it still reuses the battle physics and the bot-facing protocol from here. If the new repository depends on modules published from Tank Royale, a change needed by Robocode 2 must still be made here and released under the 1.x promise. A credible alternative is to keep Robocode 2 as new modules in this repository behind a separate build. The cheapest test comes with the server comparison already in the plan: it shows whether Robocode 2 copies what it reuses or depends on published Tank Royale modules. If it depends on them, the decision must say how a change needed by Robocode 2 is made without breaking 1.x.

A decision that met every criterion could still fail the maintainer if two repositories doubled the work of keeping documentation, releases and issues for a single person. The plan's first milestone keeps the expected support cost as part of its exit for that reason.

## Base and identity

The base is the accepted local `main` at `2ccd9c2f0`. The change and decision identities were reserved through the Git allocator on `origin`.