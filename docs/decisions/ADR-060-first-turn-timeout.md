---
id: ADR-060
type: decision
status: inferred
links: [CAP-006, ADR-012, ADR-025, ADR-042, AN-028]
title: The first turn of every round has its own timeout, 300 ms by default
author: agent
accepted-by: []
---

# The first turn of every round has its own timeout

## Context

A bot sends its first intent of a round after it has received the round's first tick, and everything it does before that intent counts against the turn timeout. That first turn is slower than any later one. The bot's runtime and Bot API run their tick and intent code for the first time, and a bot that builds tables or loads data at the start of a round does it there. With the GUI's and the runner's turn timeout of 30 ms, heavy bots skip the first turn of a battle even when they never skip again.

The robocode-api-bridge measured this with heavy LiteRumble robots (`clue:robocode-dev/robocode-api-bridge/AN-727`). In every battle each of the heavy robots it ran skipped turn 1 of round 1, and one skipped up to its first eight turns, while light robots never skipped. In that turn a cold Java Bot API used roughly 12 to 16 ms before it had processed the tick, and its first intent took another 8 to 11 ms to reach the server. The robots' own setup took from 35 ms to about 200 ms.

Classic Robocode, which those robots were written for, gives each robot up to 300 turn times (about 450 ms on the measuring machine) to reach its first `execute()` before turn 1, and gives turn 1 ten times the normal wait, in every round. Tank Royale cannot start a bot's main loop before the first tick, because the bot needs the tick's state.

## Decision

The game setup has a `firstTurnTimeout`, in microseconds, with an `isFirstTurnTimeoutLocked` flag, beside `turnTimeout` and `readyTimeout` ([game type presets and rule configuration](ADR-025-game-type-presets-and-rule-configuration.md)). It is the deadline for turn 1 of every round. Every other turn keeps `turnTimeout`.

- The deadline semantics of [turn timing](ADR-012-turn-timing-semantics.md) are unchanged: the turn ends as soon as every bot has sent its intent, and a bot that misses the deadline gets a skipped-turn event. A longer first turn therefore costs time only when a bot is slow.
- The default is 300,000 µs (300 ms) on the server and in every game type preset. The value is absolute, not a multiple of `turnTimeout`, because what it covers (a cold runtime, a cold Bot API and a bot's own setup) does not shrink when the turn timeout is lowered.
- The field is optional on the wire. When a game setup omits it, as one from an older controller does, the server uses the larger of the default and `turnTimeout`. A setup whose `firstTurnTimeout` is lower than its `turnTimeout` is rejected. Setting it equal to `turnTimeout` switches the allowance off.
- Bots can read the value. The Bot APIs report it beside the turn timeout, and report the turn timeout when the server sent no first-turn timeout, which is what an older server applies. The time left that a Bot API reports during turn 1 is counted from the first-turn timeout, so a bot that budgets its work by it gets the longer turn.
- Fewer skipped turns can change a battle's outcome, so this decision raises the server's behavior version from 2 to 3 under the [behavior version decision](ADR-042-behavior-version-epochs.md).

## Alternatives

- **Round 1 only.** The cold runtime and Bot API cost appears only in round 1, but bots also do setup at the start of every round, and Classic gives its allowance every round. Rejected by the maintainer.
- **A hidden allowance with no setting.** It would surprise bot authors and tools, which show and test the turn timeout, and could not be switched off or checked.
- **A multiple of `turnTimeout`, as Classic's ten times.** Lowering the turn timeout for fast testing would shrink the allowance below what a cold start needs.
- **Warming up the Bot APIs only.** By the bridge's measurement this recovers about 20 ms, which is not enough for the heaviest bots. Nor is it needed beside the first-turn timeout: the cold start of every Bot API fits easily in the first turn ([AN-028](../analysis/AN-028-first-turn-cold-start-in-the-four-bot-apis.md)).
- **Starting a bot's main loop before turn 1 with an initial state sent at round start.** That would match Classic more closely but changes the protocol and every Bot API's round lifecycle, for little gain over a longer first turn.

## Consequences

- Heavy bots no longer lose their first turn of a round to a cold start, provided their setup fits in 300 ms.
- A bot that hangs at the start of a round delays the round by up to 300 ms instead of one turn timeout.
- The new behavior version starts a new Rumble ranking period when it is rolled out.
- Older controllers that do not know the field get the allowance from the server. Older servers ignore the field, and bots on them see a first-turn timeout equal to the turn timeout.
