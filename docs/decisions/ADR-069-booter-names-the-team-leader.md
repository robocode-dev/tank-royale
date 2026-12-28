---
id: ADR-069
type: decision
status: inferred
links: [CAP-033, CAP-006, ADR-042]
title: The booter names the team leader, and the bot tells the server
author: agent
accepted-by: []
---

# ADR-069: The booter names the team leader, and the bot tells the server

## Context

In Classic Robocode the first robot in a team's list of members is the team leader, which has more energy and costs the team energy when it dies. Tank Royale's server never sees that list. It learns of a team from its bots, one by one, as each connects with the same team id. They connect in any order, so the server cannot tell who is first. The booter reads the list and starts the bots.

## Decision

The booter tells the first member that it is the leader, in the environment variable `TEAM_LEADER`. The Bot API passes it on in the optional field `isTeamLeader` of the bot handshake. The other bots do not send the field.

The server decides. A team has a leader only when it has at least two bots in the battle. If more than one bot of a team says it is the leader, the one with the lowest id is.

## Alternatives

- **The first bot that connects is the leader.** It needs no new field, but the leader would change from battle to battle, and the order in the team file would mean nothing.
- **The booter or the program that starts the game tells the server.** The server would not depend on what a bot says about itself. The booter has no connection to the server, though, and the program that starts the game knows only the bots that have connected.
- **A team of one also has a leader, as in Classic Robocode.** Any bot could then have twice the energy in a duel by being packed as a team.

## Consequences

- Teams whose bots use a Bot API older than 1.8.0 have no leader, and play by the earlier rules. If only the first member is newer, the team has a leader.
- The server trusts the bot, as it does when a bot says it is a droid.
- The rules change the outcome of battles between teams, so they belong to [a new behavior version (ADR-042)](ADR-042-behavior-version-epochs.md). Version 4 was not released when they were made, and covers them.
