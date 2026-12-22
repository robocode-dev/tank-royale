---
id: CAP-026-design
type: design
status: draft
links: [CAP-026]
title: Design notes for CAP-026 (interruptible event handlers in the Bot APIs)
---

# CAP-026 design

Each Bot API has an `EventQueue` that hands events to the bot's handlers on the bot's own thread. A blocking call in a handler takes a turn, and the new turn's events are dispatched inside that handler. Dispatching is therefore nested, and the queue has to know which handler it is inside.

The queue keeps the event being handled and its priority together. A nested dispatch replaces both and restores both when it ends, however it ends. The next event in the queue is then compared with the running handler:

| Priority of the next event | What happens |
|---|---|
| Higher | It is handled at once, inside the running handler. |
| The same | The running handler is interrupted if it is interruptible. Otherwise the event stays in the queue. |
| Lower | It stays in the queue. |

Events left in the queue are handled when the running handler has ended, unless they have become too old by then.

An interruption is an exception thrown through the handler and caught by the dispatch that started it. The event that caused it is still in the queue. Java and Python use a type that a handler's ordinary catch-all does not catch. .NET's `ThreadInterruptedException` and TypeScript's `EventInterruptedException` are caught by a handler that catches everything, and such a handler continues instead of ending. TypeScript keeps this exception apart from `BotStoppedException`, which ends the bot's run and must not be swallowed by a dispatch.

The interruptible mark belongs to the type of the event being handled and is cleared when its handler ends. Classic Robocode keeps the mark per priority. The result is the same, because the queue compares priorities before it reads the mark.

TypeScript has no second thread in the worker, so the end of a round is processed on the bot's stack, possibly inside a waiting handler. The queue dispatches the round's last events as if no handler were running. Java, .NET and Python dispatch them from the WebSocket thread after the bot thread has lost the round.

[TR-API-EVT-012 and TR-API-EVT-013](../../../bot-api/tests/TEST-REGISTRY.md) prove the criteria in all four languages: EVH-001 and EVH-002 with the former, EVH-003 with the latter.
