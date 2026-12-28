---
id: CH-165
type: change
status: open
links: [G-001, CAP-019]
title: Count the whole team's damage in the bonus for destroying an enemy
---

A bot that destroys an enemy gets a bonus: 20% of the damage done to it when a bullet destroyed it, and 30% when it was rammed. Tank Royale counts only the damage the bot itself has done. Classic Robocode counts what the bot's whole team has done. This plan-less change makes Tank Royale do the same. The maintainer asked for it on 2026-12-29, after it was found beside the points for hitting teammates.

## The rule

When a bot on a team destroys an enemy, the damage that counts is all the damage its team has done to that enemy in the round, by bullets and by ramming. That includes damage done by teammates that have since been destroyed. The bot that destroys the enemy gets the whole bonus, and its teammates get none. Classic does the same in `RobotStatistics.scoreBulletKill` and `scoreRammingKill`.

If two teammates have done 60 and 40 damage and the second destroys the enemy with a bullet, the bonus is 20 points. It was 8.

Nothing changes for a bot without a team. The points for the damage itself, survival and the last survivor stay the same.

## Texts

The scoring article and the descriptions of the results in the four Bot APIs speak of the damage the bot did. They are corrected. They also say that points are given for damage to "other bots", although hitting a teammate gives none, so they now say enemies.

The maintainer also asked for the changelog to explain why scoring and other rules now follow Classic: robots written for Classic must work in Tank Royale. It says too that the numbers in the physics are the same as in 1.7.0, which a comparison of the server's rules with that release confirms.

## How it is checked

- Unit tests of both bonuses with damage from a teammate, a destroyed teammate and an opponent, and of a bot without a team.
- All tests of the server. Only comments change in the Bot APIs, so they are compiled, and their tests are not affected.

## What could go wrong

- **Assumption most likely to fail:** that nobody relies on the lower bonus. Team results become higher, most for teams that shoot at the same enemy.
- **Alternative:** share the bonus between the teammates. The team's result would be the same, but the single bot's would differ from Classic.
