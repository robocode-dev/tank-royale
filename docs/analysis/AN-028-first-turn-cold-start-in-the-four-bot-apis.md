---
id: AN-028
type: analysis
status: active
links: [ADR-060, CAP-006, CAP-011]
title: The four Bot APIs need no warm-up before ready, and the TypeScript Bot API lost its tick 1 wake-up
---

# The four Bot APIs need no warm-up before ready, and the TypeScript Bot API lost its tick 1 wake-up

## Question

Should the Bot APIs warm themselves up before they report ready, so that a bot's first turn is not spent loading and compiling the code that handles a tick and sends an intent? [AN-027](AN-027-first-turn-timeout-against-heavy-classic-robots.md) showed that the 300 ms [first-turn timeout](../decisions/ADR-060-first-turn-timeout.md) removes the turn-1 skips of heavy robots on the Java Bot API, but it measured no other language. This analysis measures how long each Bot API takes to answer turn 1 when it is cold, and whether any of them still skips it.

## Method

The run took place on 2026-12-08 on Windows 11 with 16 logical processors and no other work, with OpenJDK 25.0.1, .NET SDK 8.0.428, Python 3.14.2 and Node.js 24.0.0. Server, runner and the four Bot APIs were built from `main` at `e9cbd80f2`, which includes the first-turn timeout; the .NET sample bots used the locally built package (same hash as the build output), the Python bot imported the Bot API from the working tree, and the TypeScript bots installed the locally packed tarball.

Each language ran its `SpinBot` sample bot against a second copy of itself, in five battles of ten rounds at maximum TPS with the classic preset defaults. A small WebSocket proxy sat between the bots and the server and timestamped every frame before forwarding it unchanged. A bot's response time for a turn is the time from the server's `TickEventForBot` to the bot's next `BotIntent`, both seen at the proxy; a skipped turn is a `SkippedTurnEvent` sent to the bot. The server's own turn-timing diagnostics were not usable here, as they write only sampled turns and turns around a skip.

`SpinBot` does almost nothing in a turn, so the times show the Bot API's own cold start, not a bot's setup. A bot's setup comes on top of it, as AN-027 measured for heavy robots.

## Findings

| Bot API | Turn 1 of round 1, median and max | Turn 1 of later rounds, max | Turns 10 to 200, median | Skipped turns in turns 1 to 5 |
|---|---|---|---|---|
| Java | 14.8 ms, 18.4 ms | 0.9 ms | 0.2 ms | none |
| .NET | 12.9 ms, 26.8 ms | 5.9 ms | 0.3 ms | none |
| Python | 0.8 ms, 0.9 ms | 1.4 ms | 0.5 ms | none |
| TypeScript, as on `main` | answered in 2 of 10 bot runs | 0.7 ms | 0.3 ms | 9 |
| TypeScript, with the repair below | 17.6 ms, 22.7 ms | 0.8 ms | 0.2 ms | none |

The cold start costs the Java, .NET and TypeScript Bot APIs about 13 to 18 ms in turn 1 of the first round and at most 27 ms, and nothing measurable in later rounds. Python shows no visible cold start in turn 1. Every value is far below the 300 ms first-turn timeout.

The TypeScript bots on `main` skipped turn 1 of round 1 in 8 of 10 bot runs and turn 1 of round 9 once. They were not slow: in the proxy log, a bot received tick 1 about 3 ms after round start, sent nothing, was told it had skipped the turn at 314 ms, and answered tick 2 within a millisecond. The cause is a lost wake-up in the bot worker. The main thread posts each message to the worker and then increments a shared counter and notifies it. `waitUntilFirstTickArrived()` read the counter, waited on it for up to 500 ms, and only then took the queued messages. When tick 1 was posted while the worker was still handling round start, the counter already held its new value, so the worker slept the full 500 ms with tick 1 unread. That is longer than the first-turn timeout. `waitForNextTurnWorker()`, which `go()` uses in every later turn, had the same order; there the next tick normally arrives after the worker has started waiting, so it was not seen in this run. The worker bootstrap loop already read, took and then waited, and was not affected.

The repair makes both waits read the counter, take the queued messages, and wait only when the tick still has not arrived. A message posted after the drain has also changed the counter, so the wait then ends at once. This restores [TBA-111](../capabilities/CAP-011-typescript-bot-api/criteria.md), which requires the worker to wake when the main thread notifies it. Two unit tests queue a tick with the counter already incremented and require both waits to return at once; they took the 500 ms timeout before the repair. With the repair, no TypeScript bot skipped a turn in five new battles.

## Conclusion

No Bot API needs a warm-up before it reports ready: its cold start uses less than a tenth of the first-turn timeout, and only in the first round. Warm-up is not pursued.

The TypeScript turn-1 skips were a defect in the worker's wait, not a cold start, and the first-turn timeout could not help with them, since the wait slept longer than that timeout. The repair is made together with this analysis.

## Limits

Only Windows and one version of each runtime were measured, with one simple sample bot and five battles per language. The times include the proxy's forwarding, which is the same for every language. The lost wake-up in later turns was found by reading the code and is covered by its unit test; no battle showed it.
