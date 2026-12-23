---
id: CH-142
type: change
status: open
links: [CAP-026, ADR-004, ADR-038]
title: Handle the start of a round before the bot's run, without waiting for a turn
---

# Handle the start of a round before the bot's run, without waiting for a turn

This change is plan-less: it corrects two defects found while CH-141 was reviewed, and serves no milestone.

## Why

A bot's handler for the start of a round runs before the round has a turn. Two things go wrong there:

- **Java, .NET and Python:** a call that repeats `go()` until the bot has moved, such as `forward(100)`, never returns in this handler. The thread that would receive the first turn is the one that runs the handler. The bot never plays, and it sends the server intents as fast as it can: a review counted more than half a million in five seconds.
- **TypeScript:** the handler is called only when the bot's `run()` in that round has ended. Anything the bot prepares there for the round comes too late.

A single `go()` does return in this handler, in Java, .NET and Python. No criterion says what a blocking call should do, or that the handler comes first.

## What changes

- **EVH-005 in CAP-026** states both for all four Bot APIs: the handler has ended before `run()` starts, and a blocking call in it sends the bot's commands and returns.
- **All four Bot APIs** end the repetition of `go()` when the round has had no turn.
- **TypeScript** starts the bot's run after the handler instead of before it.
- **Shared test identity TR-API-TCK-026** covers it in all four languages.

The public API, the protocol and the server do not change.

## Challenge

The assumption most likely to fail is that nobody depends on the present TypeScript order. A bot that prepares its state in the handler gets what it expects. One that cleans up there after the round would now do so before the next round, which is what the other Bot APIs do.

The credible alternative is to end the handler at the call, as EVH-004 does at the end of a round. But `go()` returns in this handler today, and in the handler for the start of a game every blocking call does. Ending the handler would skip the bot's own preparation after the call. It is not chosen. The cost is that `forward(100)` returns before the bot has moved.

A repair could pass the tests and still fail authors if a bot's normal movement in `run()` returned too early. It cannot start before the first turn, so the condition is always tested there. The full test suites and battles with ordinary bots check that.

## Identity allocation

CH-142 and EVH-005 were allocated through the repository's Git coordination. The branch itself is not published.
