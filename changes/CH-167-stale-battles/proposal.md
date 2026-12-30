---
id: CH-167
type: change
status: open
links: [G-001, CAP-034, ADR-042]
title: End stale rounds sooner
---

A round where nobody hits anybody goes on for 450 turns before the server starts to take energy from the bots. It then takes 0.1 per turn, so two bots that do nothing with 100 energy each need another 1000 turns before the round ends. The 450 turns exist to stop stale battles, above all in tournaments and the Rumble, and the slow ending wastes the time of everyone who waits. The maintainer asked for a quicker ending on 2026-12-30. This is a plan-less change.

## The rule

When no bullet has hit a bot for more than the number of turns in `maxInactivityTurns`, every bot loses 1 energy per turn instead of 0.1. Two idle bots with 100 energy are then done after 100 turns and not 1000.

- The number of turns stays at 450 by default, and it still counts only bullets that hit. Moving, ramming, and shots that miss do not start it again.
- A round where no bot can fight and no bullet is in the air already ends at once, and nobody survives it. That stays, and gets a criterion for single bots.
- `INACTIVITY_ZAP` in the Java, .NET, Python and TypeScript Bot APIs changes to 1 with the server. Bots built with an older Bot API keep the old number in their own code. Nothing else depends on it.
- The behavior version was already raised for the coming release, so it is not raised again.

This differs from Classic Robocode, which takes 0.1 per turn and also counts lost energy as activity. Following Classic was considered and turned down by the maintainer, because its rule lets passive bots keep a battle going for longer.

## What the texts say today

The texts in the Bot APIs, the schema and the web guide say that the turns count for a single bot that does nothing. They have always counted for the whole arena. All of them are corrected.

## How it is checked

- Unit tests on the server for the energy lost per turn, the length of a round between idle bots, what starts the turns again, and what does not.
- The shared Bot API test of the constant in all four languages.

## What could go wrong

- **Assumption most likely to fail:** that no useful fight goes 450 turns without a hit. A bot that dodges everything now has 100 turns left instead of 1000 before it runs out of energy. A hit starts the turns again, as before.
- **Alternative:** end the round at once when the turns are used up. That is quicker still, but the bot with most energy would lose the advantage it has earned.
