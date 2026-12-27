---
id: CH-147
type: change
status: open
links: [ADR-003, ADR-008, ADR-038, ADR-042, ADR-068, G-001]
title: Turn the gun and radar with their own motors
---

The body, gun and radar each have a motor with a highest turn rate: 10, 20 and 45 degrees per turn. Each part is also carried along by the part it sits on. The maintainer decided on 2026-12-27 that Tank Royale must follow this principle in full, also where Classic Robocode does not. The change is plan-less.

## What is wrong

- **Being independent is free at full speed.** A gun that is independent of the body must turn against the body to stay in place. The server limits the requested turn first and compensates afterwards, so the compensation costs nothing. With the body turning 10 degrees one way and the gun at full speed the other way, the gun's motor turns 30 degrees, 10 more than it can. When both turn the same way, the gun turns 20 degrees and not the 30 it could. The same applies to the radar. The documentation of the Bot APIs already says that the compensation is added first and then limited.
- **The radar compensates twice.** When the gun and the radar are both independent of the body, but the radar follows the gun, the gun already takes the body's turn away. The server takes it away once more for the radar, so the radar turns against the body although the gun stands still. This was copied from Classic Robocode on purpose.
- **Being carried counts as turning.** The Bot APIs measure how much of `setTurnGunLeft(45)` is left by looking at the gun's direction. When the body carries the gun 10 degrees, those 10 are taken off the remaining turn, and the gun stops too early. The radar has the same fault.

The first and the third fault were measured in both engines with one robot. No test of the server covers the three settings for independence.

## What changes

| Setting | What the motor adds |
|---|---|
| Gun independent of the body | The opposite of the body's turn |
| Radar independent of the gun | The opposite of what the gun's motor turned |
| Radar independent of the body | The opposite of the body's turn, unless the radar follows a gun that already compensates for it |

- A part turns by what it is carried plus what its motor turns. The motor turns the requested amount plus the compensation, limited to its highest turn rate.
- The turn rates of the gun and radar in the bot's state are what the motors turned. The change in direction is then always the sum of the rates of the part and those that carry it.
- The Bot APIs send up to 30 degrees for the gun and 75 for the radar, so that the server can use the whole motor when the compensation helps. A bot that has set a lower maximum gets that maximum as before. `getGunTurnRate()` and `getRadarTurnRate()` still answer at most 20 and 45.
- The remaining turn of the gun and radar counts only what the motor turned beyond the compensation, that is, the turn the bot asked for.
- The website explains the principle with examples.

## What does not change

- The three settings, their names and their default, which is that everything is locked together.
- With everything locked and turning the same way at a standstill, the radar still sweeps 10 + 20 + 45 = 75 degrees, and sees every bot in them.
- Classic Robocode also makes the radar independent of the body when a robot makes it independent of the gun. Tank Royale does not, and keeps it so.

## Consequences

- **The behavior version** is already raised to 4 for the next release by [the firing rules](../../docs/capabilities/CAP-028-firing-the-gun/README.md), and no release has it yet. This change belongs to the same version, so the Rumble rankings start over once and not twice.
- A bot built with an older Bot API is limited to a request of 20 and 45 degrees. It turns right in every case, but does not get the extra turn when the compensation helps.
- A bot that turns its gun or radar at full speed while it is independent turns faster or slower than before.
- The bridge for classic robots must reproduce the double compensation itself. That is a change in its own repository.
- **Assumption most likely to fail:** that no client depends on the turn rates in the state being the requested ones. The GUI, the web client, the sample bots and the tests are searched for it.
- **Alternative:** keep the double compensation as Classic Robocode has it. The maintainer considers it a fault, and prefers to have it reproduced only for classic robots.

## What changes in the accepted requirements

No capability covers turning. A new one, turning the body, gun and radar (CAP-029), gets these criteria:

- **TURN-001, Unit:** the server turns each part by what it is carried and what its motor turns, for all eight combinations of the settings.
- **TURN-002, Unit:** the compensation is part of what the motor can turn, and the radar scans the whole angle it was turned.
- **TURN-003, Unit:** the Bot APIs send a turn that leaves room for the compensation.
- **TURN-004, Unit:** the remaining turn counts only the turn the bot asked for.
