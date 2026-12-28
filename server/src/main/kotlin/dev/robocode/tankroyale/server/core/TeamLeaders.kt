package dev.robocode.tankroyale.server.core

import dev.robocode.tankroyale.server.model.BotId
import dev.robocode.tankroyale.server.model.ParticipantId

/**
 * Finds the leader of each team in a battle.
 *
 * A team has a leader when one of its bots says so when it connects, and at least two of its bots are in the battle.
 * If more than one bot of a team says it is the leader, the one with the lowest id is.
 *
 * @param participantIds is the bots in the battle.
 * @param claims is the ids of the bots that say they are the leader of their team.
 * @return the ids of the team leaders.
 */
fun findTeamLeaders(participantIds: Set<ParticipantId>, claims: Set<BotId>): Set<BotId> =
    participantIds.filter { it.teamId != null }
        .groupBy({ it.teamId }, { it.botId })
        .values
        .filter { it.size > 1 }
        .mapNotNull { members -> members.filter { it in claims }.minByOrNull { it.value } }
        .toSet()
