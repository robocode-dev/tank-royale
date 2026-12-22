---
id: CH-141
type: change
status: open
links: [CAP-026, ADR-004, ADR-038]
title: Let a blocking call outside a turn end no more than its handler
---

# Let a blocking call outside a turn end no more than its handler

This change is plan-less: it corrects a defect found while the Bot APIs were compared in battles, and serves no milestone.

## Why

Most event handlers run during a turn. A few run when the bot has no turn to take: when a round or a game ends, when the next game starts, and when the connection is lost. A blocking call such as `go()` or `forward(100)` cannot wait for a turn there, so the Bot API ends the handler with an internal exception. In .NET that is all that happens. In the other Bot APIs the exception goes on, out of the handler and into the code that receives the server's messages:

- **Java and Python:** the bot stops receiving messages. After `go()` in `onRoundEnded`, a Java bot was alive in 1 of 12 rounds and a Python bot in 1 of 3. After `go()` in `onDisconnected`, `start()` never returns, so the bot's process stays behind.
- **TypeScript:** the round's last events, such as `onWonRound`, are not handled. If the bot's own loop has already ended, the exception also ends the worker. That last part is read from the code and has not been observed.

Python has a neighbouring fault that needs no blocking call. When the server closes the connection normally, or the connection is cut off, `on_disconnected` is not called and `start()` never returns. Its message loop ends without an exception in the first case, and fails on an assertion in the second. The tests for a lost connection found it.

The bot's author sees no error that points at the call. No criterion says what should happen, so nothing was tested.

## What changes

- **EVH-004 in CAP-026** states the behaviour for all four Bot APIs: the call ends its handler, and nothing else.
- **Java, Python and TypeScript** catch the internal exception where they call a handler outside a turn. .NET already behaves this way and only gets the tests.
- **Python** reports every closed connection to the bot and then stops, as the other Bot APIs do.
- **Shared test identity TR-API-TCK-025** covers the end of a round, the end of a game, the start of the next game and a lost connection, against the mocked server. TypeScript has no next game, because its worker ends with the game.
- **The event-handling description, the test registry and the changelog** say what the APIs do.

The public API, the protocol and the server do not change. An ordinary exception thrown by such a handler is not part of this change; the Bot APIs treat it differently today.

## Challenge

The assumption most likely to fail is that the exception may be dropped at all. During a round it must reach the bot's `run()`, or a stopped bot would play on. The catch therefore belongs around the handlers that run outside a turn, and not in the general event handler, which also serves the event queue. The tests for a stopped bot and for interrupted handlers have to stay green.

The credible alternative is to let the blocking call return without waiting. The handler would then run to its end, but a loop such as `forward(100)`, which calls `go()` until the bot has moved, would never finish. .NET, the one Bot API that works, ends the handler. It is not chosen.

A repair could pass the tests and still fail authors if the bot survived but lost the next round's first turn. The cheapest check is a battle with a bot that calls `go()` in `onRoundEnded` in every round, in all four languages. If such a bot does not play every round, this change stops.

## Identity allocation

CH-141 and EVH-004 were allocated through the repository's Git coordination. The branch itself is not published.
