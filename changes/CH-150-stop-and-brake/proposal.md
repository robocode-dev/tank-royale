---
id: CH-150
type: change
status: open
links: [CAP-029, ADR-008, ADR-038, G-001]
title: Brake, count the distance and stand still as asked
---

A bot that calls `stop()` stands still for one turn and then moves on by itself. The maintainer asked on 2026-12-27 to have this and the braking repaired. A robot that stops and resumes in many ways was run on Classic Robocode and, through the bridge, on Tank Royale. It showed both faults and a third in the same code. The change is plan-less.

## What is wrong

- **Stopping.** `setStop()` clears the bot's orders in the intent, but the Bot APIs still remember the move and the turns. After the next turn they send them again, so the bot drives on while `isStopped()` returns `true`. All four Bot APIs do this.
- **Braking.** The documentation says that a bot brakes by 2 units per turn. The server lets it go from speed 8 to 0 in one turn when the target speed is 0. With a target speed in the other direction it goes from 8 to 3.
- **Remaining distance.** The Bot APIs take the next turn's move from the remaining distance before it is made. The bot reads too short a distance all the way, and `forward(100)` moves 101 units.

## What changes

- A stopped bot keeps still until it resumes or gets a new order. It behaves as if it had asked to move 0 units and turn 0 degrees, so it brakes by the normal rules, and the remaining distance and turns are 0 when it stops.
- A bot that resumes gets back what it had left when it stopped. What the server made of the old orders before it knew of the stop counts.
- The server changes the speed by at most 1 when a bot speeds up and 2 when it brakes. When a bot passes speed 0 within a turn, the rest of the turn speeds it up the other way.
- The remaining distance is counted down by the speed the bot had in the turn. What was made counts for the order that the server used, also when a late bot has given a new one.

## What does not change

- A blocking call such as `forward(100)` still does nothing but skip a turn while the bot is stopped, as documented.
- A disabled bot still stands still at once.
- The behavior version stays 4. It has not been released and already covers new rules for shots and turns.

## Consequences

- Bots stop 12 units later from full speed when they set their target speed to 0. That is the distance the documentation and Classic Robocode give.
- Bots built with an older Bot API brake right on a new server, but still move on after a stop and still move one unit too far.
- **Assumption most likely to fail:** that no bot relies on reading its old remaining distance while it is stopped. In Classic Robocode it reads 0.
- **Alternative:** keep the old remaining distance readable while stopped, as the Bot APIs do now. A blocking `forward(100)` whose handler stops the bot would then wait forever.

## What changes in the accepted requirements

- **New capability, "Moving, stopping and resuming"**, with Unit criteria MOVE-001 for braking, MOVE-002 for the remaining distance, MOVE-003 for stopping and MOVE-004 for resuming.
- **TURN-004, Unit:** the line about turns made while the bot was stopped now only speaks of turns that the server made before it knew of the stop.
- **TBA-092, TBA-093, TBA-123 and TBA-124** describe the same for the TypeScript Bot API and are corrected to match.
