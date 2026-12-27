---
id: CH-153
type: change
status: open
links: [CAP-030, CAP-029, ADR-008, G-001]
title: Turn a bot before it moves
---

The server moves a bot in its old direction and turns it afterwards. Classic Robocode turns the robot first and then moves it in its new direction. The maintainer decided on 2026-12-27 that Tank Royale does the same. The change is plan-less.

## What is wrong

- **The path.** A bot that drives and turns is always one turn behind: what it turns has no effect on its path until the turn after. At full speed with a turn of 4 degrees, its position is off by about half a unit more each turn that it goes on turning.
- **The turn rate.** The speed limits how much a bot can turn. The server uses the speed after the move, which a bot cannot read when it gives its orders. A bot that stands still and asks for a turn of 10 degrees and full speed turns 9.25 degrees.

## What changes

- The server turns the body, gun and radar first. The speed that the bot had when the turn began limits the turn of the body.
- It then changes the speed and moves the bot in its new direction.

## What does not change

- Guns are still fired before anything turns or moves.
- Scans, walls and collisions still come after the move.
- A disabled bot still stands still.
- The Bot APIs, the protocol and the behavior version. Version 4 has not been released and already covers new rules for moves and turns.

## Consequences

- A bot that turns while it drives follows another path than before. A bot that predicts its own path with the old order is off by a little until it is corrected. A bot that uses the rules of Classic Robocode is now right.
- **Assumption most likely to fail:** that no bot was tuned to the old order. The documentation never told the order.
- **Alternative:** let only the bridge for classic robots make up for the order. It cannot, as it only sends orders and the server makes the move.

## What changes in the accepted requirements

- **MOVE-005, Unit**, new in the capability "Moving, stopping and resuming": the server turns a bot before it moves it.
