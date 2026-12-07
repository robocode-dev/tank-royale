---
id: CH-126
type: change
status: open
links: [CAP-006, ADR-012, ADR-025, ADR-042]
title: Give the first turn of every round its own, longer timeout
---

# Give the first turn of every round its own, longer timeout

Bots that do real work before their first intent skip the first turn of a battle, even when they never skip again. The robocode-api-bridge measured this with heavy LiteRumble robots in `clue:robocode-dev/robocode-api-bridge/AN-727` (recorded on 2026-12-07 and not yet published from that repository's working tree). In every battle each of DrussGT, Diamond, Dookious and Firestarter skipped exactly turn 1 of round 1 at the 30 ms turn timeout, and ScalarR skipped up to its first eight turns. Light robots never skipped. In turn 1 a cold Java Bot API used roughly 12 to 16 ms before it had processed the first tick, and its first intent took another 8 to 11 ms to reach the server. The robots' own setup took from 35 ms to about 200 ms.

Classic Robocode, which the bridge's robots were written for, gives each robot up to 300 turn times (about 450 ms on the measuring machine) to reach its first `execute()` before turn 1, and gives turn 1 ten times the normal wait, in every round. Tank Royale cannot start a bot's main loop before the first tick, because the bot needs the tick's state, so the closest equivalent is a longer deadline for turn 1. This change adds that deadline as a game rule.

**What changes.**

- A new optional `GameSetup` field, `firstTurnTimeout`, in microseconds, with `isFirstTurnTimeoutLocked` alongside it, following `turnTimeout` and `readyTimeout`. It is the deadline for turn 1 of every round. All other turns keep `turnTimeout`, and the deadline semantics of turn timing (ADR-012) are unchanged: the turn ends as soon as every bot has sent its intent, so the allowance costs nothing when bots are fast.
- The default is 300,000 µs (300 ms) in every game type preset and on the server. It is an absolute time rather than a multiple of `turnTimeout`, because what it has to cover (a cold runtime, a cold Bot API and a bot's own setup) does not shrink when someone lowers the turn timeout. Setting it equal to `turnTimeout` switches the allowance off.
- When a game setup omits the field, as one from an older controller does, the server uses the larger of the default and `turnTimeout`. The server rejects a setup whose `firstTurnTimeout` is lower than its `turnTimeout`.
- The Bot APIs in Java, .NET, Python and TypeScript expose the value next to the turn timeout, so bots can see it. The runner's `BattleSetup` and the GUI's rules dialog can set it.
- Fewer skipped turns can change battle outcomes, so the server's behavior version goes from 2 to 3, as the behavior-version decision (ADR-042) requires. On the next Rumble rollout this starts a new ranking period.

The maintainer chose on 2026-12-07 that the allowance applies to every round, not only the first, and that the default is 300 ms. The choice is recorded as a decision with this change. This change serves no plan: it is plan-less follow-up work agreed after the 1.6.0 release. A separate change may later warm up the Bot APIs before a bot reports ready. This change does not depend on that.

**Allocation.** The change identity was allocated through the repository's Git coordination remote (`origin`, branch `clue/id-allocator`). The work stays on a local branch until the maintainer asks for it to be pushed.

## Challenge

The assumption most likely to undermine the change is that 300 ms covers the setup of real heavy bots. ScalarR needed about 255 ms from the start of the turn's timer on a fast 16-thread machine, which leaves little margin on a slower one. The cheapest useful test is to repeat the bridge's real-conditions measurement (`AN-727`, arm A) against a local build of this change. Expected result: no turn-1 skips for DrussGT, Diamond, Dookious and Firestarter, and ScalarR's run of early skips gone or reduced to its round-1 tail. If heavy robots still skip turn 1 at 300 ms on the measuring machine, the default or the approach is revised before acceptance.

A credible alternative is to warm up the Bot APIs only, with no rule change. AN-727's figures say this would recover about 20 ms, which is enough for robots with about 20 ms of first-turn work but not for the heaviest robots, whose setup alone exceeds 30 ms. Another alternative is to let bots start their main loop before turn 1 with an initial state sent at round start. That would match Classic more closely, but it changes the protocol and every Bot API's round lifecycle, which is a far larger change for a small gain over a long first turn.

An implementation could meet every criterion and still fail the people it is for if the server honoured `firstTurnTimeout` only in round 1, or only when the field was sent explicitly, so that the Rumble, which runs through the runner, never got the allowance. The criteria therefore cover a later round and an omitted field. It would also fail them if the behavior version stayed at 2, because then results with and without the allowance would mix in one Rumble ranking.
