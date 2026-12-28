package core

import dev.robocode.tankroyale.server.core.ModelUpdater
import dev.robocode.tankroyale.server.core.findTeamLeaders
import dev.robocode.tankroyale.server.model.*
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe

/** TEAM-001, TEAM-002 and TEAM-003: the energy of a team leader, what its death costs, and who the leader is. */
class TeamLeaderTest : FunSpec({
    tags(Tag("Unit"))

    val setup = GameSetup(
        arenaWidth = 1000, arenaHeight = 1000, maxNumberOfParticipants = 10,
        numberOfRounds = 2, maxInactivityTurns = 450, gunCoolingRate = 0.1,
        isArenaWidthLocked = true, isArenaHeightLocked = true, isMinNumberOfParticipantsLocked = true,
        isMaxNumberOfParticipantsLocked = true, isNumberOfRoundsLocked = true, isGunCoolingRateLocked = true,
        isMaxInactivityTurnsLocked = true, isTurnTimeoutLocked = true, isReadyTimeoutLocked = true
    )
    val leader = BotId(1)
    val droid = BotId(2)
    val soldier = BotId(3)
    val enemyLeader = BotId(4)
    val enemy = BotId(5)
    val participants = setOf(
        ParticipantId(leader, TeamId(1)), ParticipantId(droid, TeamId(1)), ParticipantId(soldier, TeamId(1)),
        ParticipantId(enemyLeader, TeamId(2)), ParticipantId(enemy, TeamId(2)),
    )
    // Far from each other and from the walls, so nothing but the leader's death takes energy
    val positions = participants.associate { it.botId to InitialPosition(it.botId.value * 150.0, 500.0, 90.0) }

    fun battle(leaders: Set<BotId> = setOf(leader, enemyLeader), droids: Set<BotId> = setOf(droid)) =
        ModelUpdater(setup, participants, positions, participants.associate { it.botId to (it.botId in droids) }, true, leaders)

    fun ModelUpdater.energyOf(id: BotId) = getBot(id)!!.energy

    context("TEAM-001: The leader starts with more energy").config(tags = setOf(Tag("TEAM-001"))) {

        test("Positive: The leader has 100 more than its teammates in every round") {
            val battle = battle()
            battle.update(emptyMap())

            battle.energyOf(leader) shouldBe 200.0
            battle.energyOf(droid) shouldBe 120.0
            battle.energyOf(soldier) shouldBe 100.0

            listOf(enemyLeader, enemy).forEach { battle.getBot(it)!!.energy = -1.0 }
            battle.update(emptyMap()) // ends the round
            battle.update(emptyMap())
            battle.numberOfRounds shouldBe 2
            battle.energyOf(leader) shouldBe 200.0
        }

        test("Positive: A leader that is a droid has 220") {
            val battle = battle(droids = setOf(leader))
            battle.update(emptyMap())

            battle.energyOf(leader) shouldBe 220.0
        }

        test("Negative: A team without a leader has the usual energy") {
            val battle = battle(leaders = emptySet())
            battle.update(emptyMap())

            battle.energyOf(leader) shouldBe 100.0
        }
    }

    context("TEAM-002: The team loses energy with its leader").config(tags = setOf(Tag("TEAM-002"))) {

        test("Positive: Each teammate loses 30 energy once, and the round goes on") {
            val battle = battle()
            battle.update(emptyMap())
            battle.getBot(leader)!!.energy = -1.0

            val roundEnded = battle.update(emptyMap()).lastRound!!.roundEnded

            roundEnded shouldBe false
            battle.isAlive(leader) shouldBe false
            battle.energyOf(droid) shouldBe 90.0
            battle.energyOf(soldier) shouldBe 70.0
            battle.energyOf(enemyLeader) shouldBe 200.0
            battle.energyOf(enemy) shouldBe 100.0

            battle.update(emptyMap())
            battle.energyOf(droid) shouldBe 90.0
        }

        test("Positive: A teammate with 30 energy or less is left with 0, and is disabled but not destroyed") {
            val battle = battle()
            battle.update(emptyMap())
            battle.getBot(leader)!!.energy = -1.0
            battle.getBot(droid)!!.energy = 12.5
            battle.getBot(soldier)!!.energy = 30.0

            battle.update(emptyMap())

            listOf(droid, soldier).forEach {
                battle.energyOf(it) shouldBe (0.0 plusOrMinus 1e-9)
                battle.getBot(it)!!.isAlive shouldBe true
                battle.getBot(it)!!.isDisabled shouldBe true
            }
        }

        test("Positive: The round goes on when each team has a disabled bot and one that can still fight") {
            val battle = battle()
            battle.update(emptyMap())
            battle.getBot(leader)!!.energy = -1.0
            battle.getBot(droid)!!.energy = 10.0
            battle.getBot(enemy)!!.energy = 0.0

            battle.update(emptyMap()).lastRound!!.roundEnded shouldBe false

            battle.getBot(droid)!!.isDisabled shouldBe true
            battle.energyOf(soldier) shouldBe 70.0
        }

        test("Negative: The round ends when no bot of any team can fight and no bullet is in the air") {
            val battle = battle()
            battle.update(emptyMap())
            battle.getBot(leader)!!.energy = -1.0
            listOf(droid, soldier).forEach { battle.getBot(it)!!.energy = 10.0 }
            listOf(enemyLeader, enemy).forEach { battle.getBot(it)!!.energy = 0.0 }

            battle.update(emptyMap()).lastRound!!.roundEnded shouldBe true
        }

        test("Positive: Nobody scores for the energy that is lost") {
            val battle = battle()
            battle.update(emptyMap())
            battle.getBot(leader)!!.energy = -1.0
            battle.getBot(droid)!!.energy = 10.0
            battle.update(emptyMap())
            // The rest of the team dies, so the round ends with its scores
            listOf(droid, soldier).forEach { battle.getBot(it)!!.energy = -1.0 }
            battle.update(emptyMap())

            battle.getResults().forEach { it.bulletDamageScore + it.ramDamageScore shouldBe 0.0 }
        }

        test("Negative: The death of a teammate costs the leader and the others nothing") {
            val battle = battle()
            battle.update(emptyMap())
            battle.getBot(droid)!!.energy = -1.0

            battle.update(emptyMap())

            battle.energyOf(leader) shouldBe 200.0
            battle.energyOf(soldier) shouldBe 100.0
        }

        test("Negative: A teammate destroyed in the same turn stays destroyed") {
            val battle = battle()
            battle.update(emptyMap())
            listOf(leader, droid).forEach { battle.getBot(it)!!.energy = -1.0 }

            battle.update(emptyMap())

            battle.isAlive(droid) shouldBe false
            battle.energyOf(soldier) shouldBe 70.0
        }
    }

    context("TEAM-003: Who the leader is").config(tags = setOf(Tag("TEAM-003"))) {

        test("Positive: The bot that says it is the leader is, whatever its id is") {
            findTeamLeaders(participants, setOf(soldier, enemy)) shouldBe setOf(soldier, enemy)
        }

        test("Positive: Of two bots in a team that say so, the one with the lowest id is") {
            findTeamLeaders(participants, setOf(soldier, droid)) shouldBe setOf(droid)
        }

        test("Negative: A team where no bot says so has no leader") {
            findTeamLeaders(participants, setOf(enemyLeader)) shouldBe setOf(enemyLeader)
        }

        test("Negative: A bot alone in its team or without a team is not a leader") {
            val alone = setOf(ParticipantId(leader, TeamId(1)), ParticipantId(droid), ParticipantId(soldier))
            findTeamLeaders(alone, setOf(leader, droid)) shouldBe emptySet()
        }
    }
})
