---
id: CAP-033-design
type: design
status: draft
links: [CAP-033, ADR-069]
title: Design notes for CAP-033 (team leader)
---

# CAP-033 design

The booter sets `TEAM_LEADER` for the first member in the team's list, the Bot API sends `isTeamLeader` in its handshake, and `findTeamLeaders` on the server decides who leads each team when a game starts. [The booter names the team leader (ADR-069)](../../decisions/ADR-069-booter-names-the-team-leader.md) explains the way it takes. If the first member cannot be started, nobody takes its place, so the team has no leader.

`BotInitializer` adds the leader's energy. `TurnProcessor` takes the energy from the teammates after all damage of the turn, and before it looks for bots without energy. A teammate that drops to 0 is therefore disabled in the same turn. The loss is never more than the teammate has, because a bot with less than 0 energy is destroyed. It does not go through the scoring, and it does not count as activity.

Rounds between teams with droids can go on for a while when both leaders are gone. The droids then have no radar and get no orders, and wait until [the stale round takes their energy (CAP-034)](../CAP-034-stale-rounds/README.md). Classic Robocode has this too.

`TeamLeaderTest` on the server proves TEAM-001, TEAM-002 and the server's part of TEAM-003. `TeamMemberBootTest` proves the booter's part, and the [shared Bot API case TR-API-TCK-027](../../../bot-api/tests/TEST-REGISTRY.md) proves the part of the Bot APIs in all four languages.
