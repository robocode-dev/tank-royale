---
id: CH-140
type: change
status: open
links: [CAP-011, ADR-004, ADR-038]
title: Interrupt interruptible event handlers in every Bot API
---

# Interrupt interruptible event handlers in every Bot API

This change is plan-less: it corrects a defect found by the Robocode API bridge and serves no milestone.

## Why

A bot can call `setInterruptible(true)` in an event handler. If the same kind of event occurs again while the handler is moving the bot, the handler should stop there and start again with the new event. The API documentation promises this, and Classic Robocode does it. In Tank Royale it almost never happens.

The Java, .NET and Python event queues remember which event is being handled and at which priority. When the next turn arrives during a blocking call, the turn's tick event is handled first, inside the running handler. Afterwards the queue restores the priority but not the event. It then asks whether the *tick* event is interruptible, is told no, and lets the old handler continue. The bridge measured the effect on 2026-12-22 with a probe robot: Classic Robocode interrupted every handler that was hit by a new scan (907 of 907), and the Java Bot API 1.6.0 interrupted 7 of 562. A two-line repair of the Java queue gave 1193 of 1193.

The TypeScript queue is built differently and never interrupts a handler at all. It also handles a second event of the same priority inside the first one's handler, which the other three never do, and drops the rest of a turn's events when an interruptible handler meets an event of higher priority.

Two neighbouring faults share the cause or the code:

- `rescan()` marks scan events as interruptible even when no scan handler is running. The mark stays, so the next scan handler can be interrupted although it never asked for it. Classic marks only a running handler with the priority of scan events, and only for as long as the rescan takes.
- `clearEvents()` in TypeScript also removes the bot's custom-event conditions and forgets which handler is running. The other three remove the events only.

## What changes

- **Java, the reference,** restores the current event together with its priority after each nested dispatch, and `rescan()` follows Classic.
- **.NET and Python** get the same repair.
- **TypeScript's event queue** is rebuilt on Java's model: events stay in the queue until they are handled, an event of the running handler's priority interrupts it or waits, and lower priorities wait. An interruption has its own internal exception, apart from the one that stops a bot.
- **A new capability, CAP-026,** states the behaviour once for all four Bot APIs, with EVH-001 to EVH-003. TBA-109, which describes the faulty `rescan()`, is retired in favour of EVH-003, and the requirement text above TBA-070 is corrected.
- **Shared tests** TR-API-EVT-012 and TR-API-EVT-013 run the same scenarios in all four languages. The first of them were committed before this proposal, failing, to show the defect.
- **The Python test run** reports failure when a test fails. Today it always exits with success, so a failing test cannot stop a build.
- **API documentation, the event-handling description and the changelog** say what the APIs do.

The public API, the protocol and the server do not change.

## Challenge

The assumption most likely to fail is that bots do not depend on the faulty behaviour. A bot that calls `setInterruptible(true)` today runs its handler to the end and will now be interrupted, as documented. That can change how such a bot plays. It is what the author asked for, and the changelog says so. In TypeScript every bot is affected, because events of equal priority no longer run inside each other.

The credible alternative is to keep the interruptible mark per priority, as Classic does, instead of per event type. It gives the same result once the current event is restored, because the queue compares priorities before it asks about the mark, and it would change internals the bridge reads. It is not chosen.

A repair could pass the shared tests and still fail authors if the exception were caught on its way out of the handler. In .NET and TypeScript a bot's own catch-all can do that; Java and Python use a type outside the ordinary exceptions. The cheapest useful check beyond the shared tests is the bridge's probe battle with the repaired Java Bot API. If it does not interrupt every handler, the cause is elsewhere and this change stops.

TypeScript handles the server's messages on the bot's own stack, so the last events of a round can be delivered while a handler is still running. They must not be held back by that handler's priority, and must not interrupt it from inside the message handling. A test covers this.

## Identity allocation

CH-140 and the other identities were allocated through the repository's Git coordination. The branch itself is not published.

## Result of the bridge's probe battle

The probe battle from the Challenge ran on 2026-12-22 with the repaired Java Bot API and the Tank Royale 1.4.0 runner. Every handler that was interruptible was interrupted: 1205 of 1205 after `setInterruptible(true)`, and 1201 of 1201 that called Classic's `scan()`, which the bridge maps to `rescan()`. Of the handlers that were not interruptible, 7 of 1205 ended early; the end of a round also ends a handler and probably accounts for them. .NET, Python and TypeScript were not run in a battle.
