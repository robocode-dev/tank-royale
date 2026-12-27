---
id: CAP-028-design
type: design
status: draft
links: [CAP-028]
title: Design notes for CAP-028 (firing the gun)
---

# CAP-028 design

`GunEngine` on the server handles every gun once per turn. It first fires a cool gun if the bot asks for it, and then cools the gun, whether it fired or not. A cool gun stays at zero.

The limits are applied before anything else, so that the bullet, its cost, the gun heat and the comparison with the bot's energy cannot use different values. The Bot APIs apply the same limits in `setFire`, because the bot reads the answer from there and from `getFirepower()` before the server has seen the shot. The server does not rely on them: a bot can be built with an older Bot API or without one.

A firepower of 0 asks for no shot, and a negative one is treated the same. This differs from Classic Robocode, where every request is raised to 0.1. The Bot APIs document 0 as the way to stop firing. `setFire(0)` replaces an earlier firepower of the same turn, and returns `false`, because the bot spends no energy.

A bot may spend all its energy on a shot. The server fires guns before it moves the bots, so such a bot is disabled and stands still from the turn it fires, without braking first. Its speed and turn rates are then 0 in its own state and in what other bots scan. It can act again if a bullet hit gives it energy, and the round goes on while a bullet is in the air. A bot with less energy than the shot costs does not fire. Classic Robocode instead fires with the energy that is left.

The turns between shots follow from adding the heat of the shot and taking one turn's cooling away in the same turn. The numbers in the tests were measured in Classic Robocode with a cooling rate of 0.1. They are not the heat divided by the rate, because the sums of floating-point numbers leave a small rest that takes one turn more.

`GunEngineTest` proves GUN-001 and GUN-002, and `TurnProcessorTest` proves in whole turns what happens to a bot that spends all its energy. The [shared Bot API cases TR-API-CMD-002](../../../bot-api/tests/TEST-REGISTRY.md) prove GUN-003 in all four languages.
