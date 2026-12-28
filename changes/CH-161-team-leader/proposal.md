---
id: CH-161
type: change
status: open
links: [G-001, CAP-019, CAP-006, ADR-042]
title: A team has a leader, as in Classic Robocode
---

The first member of a team is its leader. The leader starts with 100 extra energy, and when it is destroyed, each teammate still in the battle loses 30 energy. Classic Robocode has had both rules since teams came in version 0.99 in 2002. Tank Royale has neither.

The maintainer met the problem in a battle between two copies of MyFirstTeam, which went on long after it looked decided, and has asked for it to work as in Classic Robocode. The change is plan-less: it comes from that request, not from a milestone.

## What was found

Both games played MyFirstTeam against MyFirstTeam on an 800x600 arena.

| | Classic 1.11.1 | Tank Royale now | Tank Royale, droid corrected |
|---|---|---|---|
| Rounds measured | 200 | 10 | 10 |
| One team left after, on average | about 780 turns | about 1,700 turns | about 1,000 turns |
| Shots that hit in the first 400 turns | about 75% | about 17% | about 80% |

- **The leader rules are missing.** Classic's code and version history say 200 energy for the leader, 220 when it is a droid, and 30 lost by each teammate when it dies. Another 50 rounds in Classic showed the same: the leader started with 200, and a teammate with less than 30 was left at 0 and still in the battle. Tank Royale starts every leader with 100 or 120, and its death costs the team nothing.
- **The sample droid turns the wrong way.** `bearingTo` is positive to the left, but MyFirstDroid passes it to `turnRight`. It is wrong in Java, C# and Python, in the guide on team messages and in the .NET guide. Changing that one line gives the third column.
- **What is left are rounds where both leaders are gone.** The droids then get no orders and stand still until inactivity wears them down. That was so in the four rounds of the third column that took more than 1,500 turns. The leader rules make this rarer, but cannot rule it out, in Classic either.
- **The round does not end when the leader dies.** That holds for Classic too: a round ends when one team is left, and droids count as part of it. This stays as it is.
- **The sample leader turns the wrong way too.** This was found during implementation. When a bullet hits MyFirstLeader, it should turn perpendicular to the bullet, but it ends up as much as 90 degrees from that. It is wrong in Java, C#, Python and TypeScript, and so are the guides for a first bot in Java and .NET. All are corrected with this change, and so is the TypeScript droid, which had the same mistake as the other three.
- **The website says things that are not so:** that droids score double, that a team of droids alone cannot win, that a droid has a radar of 120 degrees, and that teammates cannot hurt each other. A droid has no radar, and 120 is its energy.

- **The sample droid turns its body, not its gun.** Classic's droid turns the gun, which can turn twice as fast. The maintainer wants the two to work the same, so the droid now turns its gun in all four languages and in the guides.

With the leader rules in place, the same battle was measured again with more rounds. The table shows the turns until one team is left. Classic lets a round go on for 150 turns after that, which are not counted.

| | Classic 1.11.1 | Tank Royale, droid turns its body | Tank Royale, droid turns its gun |
|---|---|---|---|
| Rounds measured | 200 | 100 | 100 |
| Average, with twice the standard error | 779 ± 92 | 734 ± 88 | 686 ± 80 |
| Median | 555 | 594 | 545 |
| Rounds over 1,500 turns | 12% | 9% | 8% |

The differences are within the uncertainty. The first measurements had 8 and 10 rounds, too few to compare the two games: round lengths vary from under 300 to over 2,000 turns.

## The rules

- The leader is the first bot in the team's list of members.
- The leader starts each round with 100 more energy than it would otherwise have: 200, or 220 for a droid.
- When the leader is destroyed, whatever the reason, each teammate that is still in the battle loses 30 energy in the same turn. The loss cannot destroy a teammate. One with less than 30 is left at 0, and is disabled like any other bot without energy.
- Nobody gets points for the 30 energy.
- A team with only one bot in the battle has no leader. In Classic such a team would get the extra energy, and then any bot could have 200 energy in a duel by being packed as a team.

## How the server knows the leader

The server learns of a team from its bots when they connect, in no fixed order, so it cannot tell who is first in the list. The booter can. It marks the first member when it starts the team, the Bot API passes the mark on when it connects, and the server uses it. This adds one optional field to the protocol, next to the one that says that a bot is a droid, and is written down as a decision.

- **Bots with an older Bot API** do not send the mark. Their team has no leader and plays by today's rules.
- **If two bots of a team say they are the leader,** only the one with the lowest bot id is.
- **Classic robots through the bridge** get the rules when the bridge uses the new Bot API and marks the first member. That is a change in the bridge's own repository.

## Rumble

The rules change results, in TwinDuel and team battles. The version number that tells the Rumble which rules a battle was played by has already gone up for 1.8.0 and is not released yet, so it does not have to go up again. The rankings start over once, as already planned.

## Found and corrected along the way

The tests of the Java Bot API failed twice on a computer that was fully loaded. The bot could get its first turn before the Bot API had stored the connection, and then failed in `go()`. The connection is now stored when it opens. This restores what the Bot API promises and changes no rule.

The C# sample bots could not be built, so no C# team could be tried. Their project files named older versions of five packages than the Bot API needs, and the build stopped with error NU1605. The published sample bots of 1.7.0 have the same fault. The project files now name only the Bot API, which brings the packages it needs.

## Not part of this change

Teams of TypeScript bots do not work, and did not before. The TypeScript Bot API never tells the server that a bot is a droid, and a text sent as a team message arrives with an extra layer of JSON, so MyFirstDroid ignores its orders. The leader rules do work for them. The two faults need their own change, because the second one can change what existing bots receive.

The first time a C# team with several copies of the same bot is started, the copies are built at the same time in one folder and can stop each other. The next start works. This is a fault in how the booter starts .NET bots, not in the leader rules, and needs its own change.

## How it is checked

- Tests of the server for the energy at the start, the loss, a teammate with less than 30, a leader that dies in the same turn as a teammate, a team of one, a missing mark and two marks.
- The same test of the mark in all four Bot APIs, and a test that the booter marks the first member only.
- The same battle as above in both games, with the numbers put side by side.
- The maintainer plays two copies of MyFirstTeam in the GUI.

## Human evidence

The maintainer played two copies of MyFirstTeam against each other in the GUI on 2026-12-28, with the Java sample bots built from this change. They were asked to watch the energy at the start, whether the droids turn only the gun and mostly hit, and whether the droids of a team lose 30 energy each when their leader is destroyed. They answered that it works as expected.

## Documentation

- **Bot APIs:** the documentation of droids and of teammates says who the leader is and what it means, in Java, .NET, Python and TypeScript.
- **Website:** the pages on team strategies, starting bots and teams, team messages, and getting started get the rules, and the wrong statements above are corrected.
- **Protocol documentation, changelog** and the sample droids.
- **Classic Robocode and Book of Robocode** are changed in their own repositories, outside this change.

## What could go wrong

- **Assumption most likely to fail:** that team authors want Classic's rules. They reward protecting one bot, and make the order of the members matter. Existing teams get a leader without having chosen one. The changelog says so.
- **Alternative:** the whole team dies with its leader. The round would end at once, but Classic has no such rule, and it hits teams whose other bots fight well by themselves.
- **Alternative:** correct only the sample droid. That removes most of the wait in this battle, but Classic teams still play by other rules here than at home.
- **Alternative:** let the server take the first bot that connects as the leader. That needs no new field, but the leader would change from battle to battle.
