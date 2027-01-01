---
id: CAP-035-design
type: design
status: draft
links: [CAP-035]
title: Design notes for CAP-035 (bullets in flight)
---

# CAP-035 design

`TurnProcessor` fires the guns, moves the bullets, finds what they hit, and then moves the bots. A bullet fired in turn 10 has flown one step at the end of turn 10 and two at the end of turn 11, so a bot that knows when a bullet was fired also knows how far it has come. `BulletLine` is the step a bullet has just made.

The bots have not moved yet when the bullets are tested. They stand where the last tick said they were, which is also what the bot that fired had to go by.

`CollisionDetector` finds every possible hit first and then uses them in order: bots, other bullets, walls. A bullet that has been used is gone for the rest of the turn. A bot fires from its centre, so without this order its new bullet could stop one that is already inside the bot.

Classic Robocode handles one bullet at a time, in random order, and tests the wall, the bots and then the other bullets. This is different here:

- A bullet that reaches a bot or another bullet, and the wall, in the same step does not hit the wall.
- All bullets have moved before any is tested, so the result does not depend on chance.
- Two bullets from the same bot can hit each other. That needs a slow bullet with a faster one behind it.

A bot that a bullet destroys is still in the arena until the end of the turn, where it is counted and its death is told, but it does not move and the others pass through it. It sent its orders before the bullet came, so its team messages are still delivered. Classic Robocode drops them, but the Bot APIs promise delivery.

The positions in the events are the ones Classic Robocode gives. Where two bullets met is not calculated; it is somewhere on the step that starts at the position given.
