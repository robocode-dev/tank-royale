---
id: CH-149
type: change
status: open
links: [CAP-029, ADR-008, ADR-038, ADR-042, G-001]
title: Tell a bot how much of its gun and radar turn was made
---

A bot that asks for `setTurnGunLeft(45)` reads from `getGunTurnRemaining()` how much is left. The Bot APIs work this out themselves after each turn, and can get it wrong. The maintainer asked on 2026-12-27 to have this solved. The change is plan-less.

## What is wrong

The tick has the new directions of the body, gun and radar, but not how much of the turn a bot asked for was made. That depends on whether the gun and radar were independent of the parts below them, because a part that is carried has not turned itself. The Bot APIs use the settings of the last intent they sent. An intent that is sent after the server ended the turn, but before the tick for that turn arrived, was not the one the server used. If it changed a setting, up to 10 degrees of the gun's turn and up to 30 of the radar's are counted wrong, and the part stops too early or turns too far.

## What changes

- The tick a bot gets has two new optional fields, `gunTurnMade` and `radarTurnMade`. They say how many degrees of the requested turn the server made in that turn. That is what the motor turned, less what it turned to compensate.
- The Bot APIs count the remaining turn down by these numbers when the tick has them.
- With a server that does not send them, up to 1.7.0, the Bot APIs count as they do now, from the directions and the last settings sent.

## What does not change

- The API that a bot author sees. The numbers are used inside the Bot APIs only.
- How the server turns the parts, so the behavior version stays.
- Observers and the recordings do not get the fields, since they are only for the bot itself.

## Consequences

- A Bot API that does not know the fields ignores them, and one that does works with every server, so old and new versions can be mixed.
- Two ways of counting stay in each Bot API as long as servers up to 1.7.0 are supported.
- **Assumption most likely to fail:** that every Bot API ignores fields it does not know. Released versions are checked for it.
- **Alternative:** send the three settings back with the tick. The Bot APIs would then still repeat the server's calculation in four languages.

## What changes in the accepted requirements

- **TURN-004, Unit:** the remaining turn is reduced by what the server reports. The rule for the settings applies only to a server that does not report it.
- **TURN-005, Unit, new:** the server reports how much of the requested turn of the gun and radar it made.
