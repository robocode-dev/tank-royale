---
id: CAP-026-design
type: design
status: draft
links: [CAP-026]
title: Design notes for CAP-026 (interruptible event handlers in the Bot APIs)
---

# CAP-026 design

Each Bot API has an `EventQueue` that hands events to the bot's handlers on the bot's own thread. A blocking call in a handler takes a turn, and the new turn's events are dispatched inside that handler. Dispatching is therefore nested, and the queue has to know which handler it is inside.

The queue keeps the event being handled and its priority together. A nested dispatch replaces both and restores both when it ends, however it ends. Critical events come first in the queue, then older turns before newer, then higher priorities before lower. Only the first event in the queue is compared with the running handler:

| Priority of the next event | What happens |
|---|---|
| Higher | It is handled at once, inside the running handler. |
| The same | The running handler is interrupted if it is interruptible. Otherwise the event stays in the queue. |
| Lower | It stays in the queue. |

An event that stays holds back everything behind it, so a second event from the handler's own turn delays both the next turn's tick event and an interruption. Classic Robocode does the same. The bot's own death also holds back the other events of its turn, because it is critical and has the lowest default priority. Here the Bot APIs differ from Classic Robocode, which orders by turn and priority only and so handles the death last in its turn. Events left in the queue are handled as soon as the running handler has ended, as in Classic Robocode. Every dispatch first drops the events that are too old and not critical, and a dropped event no longer holds back the events behind it. A handler that blocks for several turns can therefore still be interrupted, or have newer events handled inside it.

A dispatch goes on to the newest turn that has been dispatched, which is not always the turn it began with. A handler can make a blocking call and so dispatch a later turn. When it ends, the dispatch that started it also considers the events of that later turn, which can then interrupt the handler outside it or run inside that one. Events of a turn that no blocking call has reached yet are left alone, because they arrive on another thread while the bot still sees the previous turn.

An interruption is an exception thrown through the handler and caught by the dispatch that started it. In .NET, `EventHandler.Publish` calls the handler and catches the exception first. The event that caused it is still in the queue. Java and Python use a type that a handler's ordinary catch-all does not catch. .NET's `ThreadInterruptedException` and TypeScript's `EventInterruptedException` are caught by a handler that catches everything, and such a handler continues instead of ending. TypeScript keeps this exception apart from `BotStoppedException`, which ends the bot's run and must not be swallowed by a dispatch. The dispatch of a round's last events is the exception: the bot has already been stopped, so there it ends only the handler that made a blocking call, and the other last events are still handled.

The interruptible mark belongs to the type of the event being handled and is cleared when its handler ends. A new round clears all marks, because a handler from the previous round may still be running. Classic Robocode keeps the mark per priority. The result is the same, because the queue compares priorities before it reads the mark.

The queue dispatches a round's last events as if no handler were running. TypeScript has no second thread in the worker, so it processes the end of a round on the bot's stack, possibly inside a waiting handler. Java, .NET and Python dispatch the last events from the WebSocket thread after the bot thread has lost the round, and a handler that does not stop in time may still be running then.

Some handlers do not belong to a turn and are called without the queue, on the thread that receives the server's messages: those for the connection, for the start and end of a game, and for the start and end of a round. When a round or a game has ended or the connection is lost, a blocking call in the handler has no turn left to wait for, and it ends the handler with the exception that otherwise ends the bot's run. The code that calls the handler catches that exception, so that the rest of the message is processed and the next message is received. In Java, Python and TypeScript this is done where these handlers are called, because inside the queue the same exception has to go on to the bot's `run()`. In .NET, `EventHandler.Publish` does it for all handlers. Java, .NET and Python recognize such a call because it is not made on the bot's own thread. The TypeScript worker has only one thread, so it marks that it is calling such a handler.

When a game or a round starts, the bot has not had a turn in it yet. There `go()` sends the bot's intent and returns, so the handler goes on. A new game therefore clears the last turn of the previous one. A call that repeats `go()` until the bot has moved, such as `forward(100)`, stops repeating when the round has had no turn. The handler for the start of a round holds back the first turn until it ends, so waiting for that turn would never finish. The call then returns before the bot has moved.

The bot's `run()` waits for the first turn of the round and so starts after the handler. In Java, .NET and Python its thread is started before the handler is called and waits there. The TypeScript worker has one thread and returns from starting the run only when the run has ended, so it calls the handler first.

A lost connection stops the bot in the same way however it is lost. Which handler tells the bot differs: a connection that the server closes always gives the event for a disconnection, but for one that is cut off or fails, the WebSocket library of each language decides whether the bot gets that event, the one for a connection error, or both. A message that the Bot API cannot process, such as one of an unknown type, counts as a failed connection in Java, .NET and Python. A TypeScript bot is told about a message of an unknown type, or one that is not valid JSON, as a connection error and goes on, because its connection still works.

A TypeScript bot that runs without a worker, as in a browser, never waits, so there a blocking call does not end its handler. The TypeScript worker takes part in one game, and after it only waits for its connection to end, so only the other three can play another game on the same connection.

[TR-API-TCK-025 and TR-API-TCK-026](../../../bot-api/tests/TEST-REGISTRY.md) prove EVH-004 and EVH-005 with a bot on its own thread against the mocked server in Java, .NET and Python. In TypeScript the worker's messages are processed directly, without a worker thread.

[TR-API-EVT-012 and TR-API-EVT-013](../../../bot-api/tests/TEST-REGISTRY.md) prove the other criteria: EVH-001 and EVH-002 with the former, EVH-003 with the latter. The shared scenarios drive the event queue alone in all four languages. Java, .NET and Python also run a bot on its own thread against the mocked server, because the interruption has to pass through the bot's own blocking call to end the handler. TypeScript makes the blocking call without a worker thread, and in worker mode with the wait for the next turn replaced.
