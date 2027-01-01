---
id: CH-169
type: change
status: open
links: [G-001, CAP-035, ADR-008, ADR-042]
title: Move the bullets before the bots, and let a bot stop a bullet before another bullet does
---

The server moves a bullet one step and then tests the step after it. A hit is therefore found, and told to the bots, one turn earlier than in Classic Robocode. A new bullet can hit another bullet that only its second step reaches, and the bots are told of that hit in the same tick as of the shot. The server also looks for bullets that hit each other before it looks for bullets that hit a bot, so a bullet that has reached a bot can be stopped by the bot's own new bullet inside it.

Robots from Classic Robocode rely on seeing a shot before they are told what it hit. LifelongObsession 0.5.1 fails in every battle through the Robocode API bridge for that reason: none of three battles of 35 rounds had a result. This is a plan-less change, which the maintainer asked for on 2027-01-01.

## The rule

In each turn the server fires the guns, then moves the bullets one step and finds what they hit in that step, and then turns and moves the bots. This is the order of Classic Robocode.

- A bullet is tested on the step it has just made, from the turn it is fired. A hit comes one turn later than today.
- A bullet normally hits the same bots as today, because the bots stand where they stood when today's server tested the same step. There are a few exceptions. The first step from the gun is now tested too, so a bot right in front of the gun is hit in the turn of the shot. A bot that was rammed to death is gone when the bullet arrives. And a hit that would come after the round has ended is not made.
- In one step, a bot stops a bullet before another bullet does, and a wall comes last.
- The events give a bullet's position as Classic Robocode does: in a hit on a bot, where the bullet came to; in a hit on another bullet, where each bullet was before the step.
- A bot that a bullet destroys does not move in that turn, and cannot be rammed in it. One that a bullet disables stands still in the same turn. What such a bot sent for the turn still counts: its team messages are delivered, and its colors, drawings and output are shown. This now holds for every disabled bot.
- A destroyed bot stays destroyed. Today it comes back to life when its own bullet hits in the same turn, and it could now even move.
- The behavior version goes from 4 to 5, because the outcome of a battle can change. **The Rumble's live rankings start over when the Rumble takes the release into use.** The Rumble keeps its pinned version until the maintainer moves it.

Classic Robocode tests the wall first, so a bullet that reaches a bot or another bullet and passes the wall in one step counts as a miss there. That is not followed: today such a bullet hits, and the wall is behind what it hit. Classic Robocode also drops the team messages of a bot that is destroyed in the turn it sends them. That is not followed either, because the Bot APIs promise that a message that was accepted is delivered.

## How it is checked

- Unit tests on the server for the turn in which a bullet hits a bot and another bullet, for what comes first in a step, for the positions in the events, and for a bot that is destroyed or disabled before it would have moved.
- All tests of the server and the Battle Runner, and the fixed-input regression test with the new behavior version.
- LifelongObsession through the Robocode API bridge, with the server before and after, and the bridge's own tests against this server. Result: none of 3 battles completed before, and 8 of 9 after. The ninth stopped in another part of the robot, after it had skipped turns. The bridge's tests all passed in one of two runs. In the other, one test failed because the notice of a skipped turn came late on a busy machine. That test also fails now and then with the released server 1.8.0 and with main without this change.

## What could go wrong

- **Assumption most likely to fail:** that no bot relies on today's extra turn. A bot that compares the turn of a hit with the flight of the bullet was tuned for a hit one turn earlier. The changelog tells how to check.
- **Alternative:** only look for hits on bots before hits on bullets. It was tried, and LifelongObsession still failed in all of three battles.
- **Alternative:** delay the events in the bridge. The energy of the bots would then still change a turn too early, and a bullet would still be gone before a robot had seen it.
