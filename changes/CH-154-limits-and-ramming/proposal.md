---
id: CH-154
type: change
status: open
links: [CAP-030, C-004, ADR-008, G-001]
title: Use the last maximum speed, and count each ramming
---

Two robots from Classic Robocode played very differently on Tank Royale: one stood still and one lost its energy too slowly. Each showed a fault, one in the Bot APIs and one in the server. The maintainer decided on 2026-12-28 to repair both. The change is plan-less.

## What is wrong

- **The maximums.** The documentation says that `setMaxSpeed` and the maximum turn rates are used when `go()` is called, and that the last call before it counts. The Bot APIs use the maximum as it was when the bot asked to move or turn. A bot that calls `setMaxSpeed(0)`, `setForward(100)` and `setMaxSpeed(8)` every turn never moves. A maximum that is lowered after the order has no effect until the turn after.
- **Ramming.** When two bots drive into each other, both ram. In Classic Robocode each ramming costs both robots 0.6 energy, so they lose 1.2 each. Tank Royale takes 0.6 for the whole collision, also when no bot rams.

## What changes

- A new maximum counts for the orders the bot has already given, also in the same turn. This is so for the speed and for the turn rates of the body, gun and radar, in all four Bot APIs.
- Each bot that rams costs both bots 0.6 energy. Two bots that ram each other lose 1.2 each. Bots that touch without ramming lose nothing.

## What does not change

- The score for ramming. Each ramming bot already gets points for 0.6 damage.
- Which bot counts as ramming, and that a ramming bot stops.
- Two bullets that meet on the same line still destroy each other. In Classic Robocode they pass through each other, which is an error there.
- The behavior version stays 4. It has not been released.

## Consequences

- Rounds where two bots keep driving into each other end sooner.
- The rules for the game change for bots that ram. The maintainer accepts this exception from the stable rules (C-004), because the documentation and Classic Robocode should agree with the server.
- **Assumption most likely to fail:** that no bot depends on a maximum taking effect only for later orders.
- **Alternative for ramming:** keep 0.6 for a collision. The bridge for classic robots cannot make up for it, because the server takes the energy.

## What changes in the accepted requirements

- **MOVE-006, Unit**, new: the last maximum counts for the orders of the turn.
- **MOVE-007, Unit**, new: each ramming costs both bots 0.6 energy.
