---
id: CH-146
type: change
status: open
links: [ADR-003, ADR-008, ADR-038, ADR-042, G-001]
title: Limit the firepower everywhere, and cool the gun in the turn it fires
---

A bot that calls `setFire(98)` pays 98 energy for a bullet of power 3. A bot that asks for less than 0.1 is told that it fires, and nothing happens. And a gun needs one turn more to cool than in Classic Robocode. The maintainer asked for all three to be repaired on 2026-12-27, everywhere in Tank Royale, with tests that fail before the repair. The change is plan-less.

## What is wrong

- **Above 3.** The server limits the bullet's power and the gun heat to 3, but takes the requested firepower from the bot's energy. It also compares the requested value with the bot's energy, so a bot with 50 energy that asks for 98 does not fire at all. The Java, .NET and Python Bot APIs send the value unchanged and refuse it when the energy is lower. The TypeScript Bot API refuses every value above 3, so the same bot fires in one language and not in another.
- **Below 0.1.** The server does not fire. The Java, .NET and Python Bot APIs return `true` from `setFire(0.05)` all the same, and TypeScript returns `false`. The documentation of the Bot APIs says both that the gun does not fire and that the firepower is raised to 0.1.
- **Gun cooling.** The server either fires a gun or cools it in a turn. Classic Robocode does both, so its next shot comes one turn earlier. Measured with both engines at the usual cooling rate of 0.1, the next shot comes after 13 turns in Classic Robocode and 14 in Tank Royale at firepower 1, and after 16 and 17 at firepower 3.

None of this is new. The code of the oldest tagged version, 0.9.12 from February 2022, already takes the requested firepower from the energy. No test asked for more than 3.

## What changes

| Requested firepower | Server and all four Bot APIs |
|---|---|
| Above 3 | Counts as 3: for the bullet, the energy it costs, the gun heat, and the comparison with the bot's energy. |
| 0.1 to 3 | As today. |
| Above 0 and below 0.1 | Counts as 0.1, as in Classic Robocode. |
| 0 or below | Does not fire. |

- The Bot APIs send the limited value, `getFirepower()` returns it, and `setFire` returns `true` when the bot has the energy for the limited value and the gun is cool. A value of 0 or below is sent as 0.
- The gun cools in the turn it fires, like in every other turn.
- The server applies the limits itself, so that bots built with an older Bot API are also treated right.

## What does not change

- A bot must have more energy than the shot costs. Classic Robocode lets a bot fire with the energy it has left. That is a rule of its own and not part of this request.
- 0 means "do not fire", which the Bot APIs document as the way to stop firing. Classic Robocode has no such value and fires with 0.1. The bridge for classic robots already raises it itself.
- A value that is not a number is refused as today.

## Consequences

- **A new behavior version.** The changes can alter the outcome of a battle, so [the behavior version](../../docs/decisions/ADR-042-behavior-version-epochs.md) goes from 3 to 4. The Rumble starts a new ranking period when a release with this change is rolled out, and the rankings start over. The release and that roll-out are not part of this change.
- Every bot fires about 6 to 8 percent more often than before when it fires as soon as it can. A bot that counts the turns itself, instead of reading the gun heat, fires one turn too late as before.
- **Assumption most likely to fail:** that no other code depends on the gun heat after a shot being exactly `1 + firepower / 5`. The bot now sees that value less the cooling of one turn. The tests, the sample bots and the mocked servers are searched for it.
- **Alternative:** repair only the energy, and refuse values outside the range as TypeScript does. The maintainer's request covers both ends of the range, Java is the reference for the Bot APIs, and Classic Robocode limits the value, so limiting is chosen.

## What changes in the accepted requirements

No capability covers the rules for firing. A new one, firing the gun (CAP-028), gets these criteria:

- **GUN-001, Unit:** the server counts a firepower above 3 as 3 and one between 0 and 0.1 as 0.1, for the bullet, its cost, the gun heat and the comparison with the bot's energy, and does not fire at 0 or below.
- **GUN-002, Unit:** the server cools the gun in the turn it fires, so that the next shot comes as many turns later as in Classic Robocode.
- **GUN-003, Unit:** `setFire` limits the firepower in the same way in the Java, .NET, Python and TypeScript Bot APIs.
