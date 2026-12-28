---
id: CH-164
type: change
status: open
links: [G-001, CAP-019]
title: Give no points for hitting a teammate
---

A bot scores when it hits or destroys a teammate, exactly as if the teammate were an enemy. A team can therefore raise its result by attacking its own members. This plan-less change removes those points, as in Classic Robocode.

## What was found

The Robocode API bridge ran a team whose members shoot their own leader, on both engines. Tank Royale gave the two teams 1539 and 1206 points where Classic gave 630 and 660. `ScoreTracker` adds the damage of every bullet and ramming without asking who the victim is. The scoring article already says that points are given for damage to enemies. No acceptance criterion covers it, so this change adds one.

## The rule

A bot gets no points for bullet damage, ramming, or destroying a bot, when the victim is on its own team. Classic has the same test for all four (`BulletPeer` and `RobotPeer.checkRobotCollision`).

Nothing else changes. A teammate still loses energy when it is hit, the shooter still gets energy back for the hit, and the events are the same. That is also how Classic does it. A bot without a team has no teammates, so its points stay the same.

## Not in this change

Classic counts the damage the whole team has done to an enemy when it gives the bonus for destroying it. Tank Royale counts only what the bot that destroyed it has done. That is a separate difference, and the maintainer decides about it separately.

## How it is checked

- Unit tests of the points for each of the four, against a teammate and against an enemy.
- The bridge's team battle on both engines. Over ten rounds with a local build, each engine gave one of the two teams 120 points for bullet damage and 24 for destroying a bot, from bullets that missed the leader and hit an enemy, and the other team none. Neither gave points for ramming.

## What could go wrong

- **Assumption most likely to fail:** that no team counts on these points. Such a team would lose them, which is the purpose.
- **Alternative:** drop the hits where collisions are found. The score tracker already decides who is a teammate for the survival points, so the test belongs there.
