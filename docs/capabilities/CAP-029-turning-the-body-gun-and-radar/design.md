---
id: CAP-029-design
type: design
status: draft
links: [CAP-029, ADR-068]
title: Design notes for CAP-029 (turning the body, gun and radar)
---

# CAP-029 design

`TurnProcessor` on the server turns the parts from the bottom up, because each needs to know what the motors below it turned. The compensation is added to the requested turn before the motor is limited. The body's motor is limited by the bot's speed first, so the gun and radar compensate for the turn the body really makes.

A radar that follows an independent gun is carried by the gun's own turn only, so there is no turn of the body left to take away. Classic Robocode takes it away again and turns the radar against the body. [The gun and radar turn with their own motors (ADR-068)](../../decisions/ADR-068-gun-and-radar-turn-with-their-own-motors.md) explains why Tank Royale does not.

A bot that asks for a turn of 45 degrees does not know how much of it the gun can make in a turn. That depends on the body, which depends on the speed in the turn to come. The Bot APIs therefore send more than the motor can turn, up to what it can reach when all parts below turn the same way, and the server limits the motor. A bot that has set a lower maximum has asked for a slower part, so its maximum is sent as it is. What the bot reads from `getGunTurnRate()` and `getRadarTurnRate()` keeps its documented range.

The server's tick has the directions of the parts, but not how much of a request was made. The Bot APIs work it out from how far the directions moved and from the settings for independence in the last intent they sent. A bot that is late can change a setting before the tick for the turn before arrives, so the current settings would be wrong. The TypeScript Bot API runs the bot in a worker that takes a tick only when the bot waits. Its main thread, which has the connection, therefore passes the sent settings on with each tick. An intent that is sent after the server ended the turn, but before its tick arrived, is taken for the one the server used. If it changed a setting, the remaining turn is counted wrong for that turn, because the tick does not tell which settings were used.

An older Bot API sends at most 20 and 45 degrees and counts carried turns as before. The server treats its requests by the same rules.

A classic robot that ran through every combination of the settings with small and large turns in both directions was compared on Classic Robocode and, through the bridge, on this server and Java Bot API. The turns and the remaining turns were the same, except where the gun and radar are both independent of the body and the radar follows the gun.

`TurnProcessorTest` proves TURN-001 and TURN-002. The [shared Bot API cases TR-API-CMD-001 and TR-API-CMD-004](../../../bot-api/tests/TEST-REGISTRY.md) prove TURN-003 and TURN-004 in all four languages, and a test in each language, such as `RemainingTurnTest`, follows a bot through a turn.
