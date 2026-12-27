---
id: CH-156
type: change
status: open
links: [CAP-030, G-001]
title: Start a new round without the orders from the round before
---

A bot that extends `BaseBot` directly can start a round with a speed or turn it asked for in the round before. The review of the change to the maximums found this, and the maintainer asked for the repair on 2026-12-28. The change is plan-less.

## What is wrong

- A `BaseBot` sets rates in its intent, and the Bot APIs clear them after the first intent of a round. Rates that are set later stay in the intent, so the first intent of the next round still has them.
- A maximum set in the new round does not limit such a rate. It also does not limit a rate the bot asked for before its first turn, such as in its constructor.

## What changes

- When a round or game starts, what the bot asked for in the round before is dropped, in all four Bot APIs.
- What the bot asks for before its first turn, in its constructor, `onGameStarted` or `onRoundStarted`, still counts in the first turn, and the maximums limit it.

## What does not change

- A `Bot`. It works out its rates from its orders in each turn, and these are empty when a round starts.

## Consequences

- **Assumption most likely to fail:** that no bot relies on its old speed being sent again in the first turn of a round. The server starts the bot standing still, and a bot that asked only in its first turn already lost the speed.
- What a bot asks for in `onRoundEnded` is dropped too, because the round before is not over for the Bot API until the next one starts.
- **Alternative:** drop everything when a round starts. That would take away what a bot asks for in its constructor or in `onGameStarted`, which works today.

## What changes in the accepted requirements

- **MOVE-008, Unit**, new: a round starts without what the bot asked for in the round before.
