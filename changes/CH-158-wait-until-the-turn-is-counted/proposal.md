---
id: CH-158
type: change
status: open
links: [CAP-030, G-001]
title: Let a bot go on only when the Bot API has counted the turn
---

A bot can lose the orders it gives at the start of `run()`. A test that sometimes failed showed it on 2026-12-28, and the maintainer approved the repair the same day. The change is plan-less.

## What is wrong

- In Java, .NET and Python one thread takes the ticks from the server and another runs the bot. The Bot API first stores a new tick, then counts what was made in the turn and works out the next intent, and then wakes the bot.
- The bot's thread looks only at whether a tick is stored. If it looks before the turn is counted, it does not wait. At the start of a round the Bot API then clears the orders that `run()` has just given. A `setForward(100)` that is called once is never carried out.
- In a later turn, such a bot reads what was left before the turn.

## What changes

- The bot's thread waits until the Bot API has counted the turn. This is so before `run()` starts and when `go()` returns, in the Java, .NET and Python Bot APIs.
- In Python the events of a tick are queued before the tick is stored, as in Java. A bot that asked for its events in between missed those of the new turn until its next `go()`.

## What does not change

- TypeScript. The bot and its ticks share one thread, so a tick is always taken in completely before the bot goes on.
- A bot that is late still gets a tick while it works. The turn is counted while the bot runs, as CAP-030 describes.

## Consequences

- **Assumption most likely to fail:** that nothing stores a tick without counting the turn. The bot would then wait for ever. Only one place stores ticks, and it counts the turn right after.
- **Alternative:** store the tick after the turn is counted. The counting itself reads the stored tick, so that would need more changes.

## What changes in the accepted requirements

- **MOVE-009, Unit**, new: a bot goes on only when the turn has been counted.
