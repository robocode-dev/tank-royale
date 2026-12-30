package core

import dev.robocode.tankroyale.server.core.ModelUpdater
import dev.robocode.tankroyale.server.model.*
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.shouldBe

/** STALE-001 and STALE-002: how a round ends where nobody hits anybody. */
class StaleRoundTest : FunSpec({
    tags(Tag("Unit"))

    val maxInactivityTurns = 100
    val setup = GameSetup(
        arenaWidth = 1000, arenaHeight = 1000, maxNumberOfParticipants = 10,
        numberOfRounds = 2, maxInactivityTurns = maxInactivityTurns, gunCoolingRate = 0.1,
        isArenaWidthLocked = true, isArenaHeightLocked = true, isMinNumberOfParticipantsLocked = true,
        isMaxNumberOfParticipantsLocked = true, isNumberOfRoundsLocked = true, isGunCoolingRateLocked = true,
        isMaxInactivityTurnsLocked = true, isTurnTimeoutLocked = true, isReadyTimeoutLocked = true
    )
    val shooter = BotId(1)
    val target = BotId(2)
    val participants = setOf(ParticipantId(shooter), ParticipantId(target))

    /** The shooter faces the target, which stands [distance] units to its right. */
    fun battle(distance: Double = 200.0, shooterDirection: Double = 0.0) = ModelUpdater(
        setup, participants,
        mapOf(
            shooter to InitialPosition(300.0, 500.0, shooterDirection),
            target to InitialPosition(300.0 + distance, 500.0, 90.0),
        ),
        participants.associate { it.botId to false }, true, emptySet()
    )

    fun ModelUpdater.energyOf(id: BotId) = getBot(id)!!.energy
    fun ModelUpdater.idle(turns: Int) = repeat(turns) { update(emptyMap()) }
    fun ModelUpdater.roundEnded() = update(emptyMap()).lastRound!!.roundEnded
    fun ModelUpdater.fireOnce() {
        update(mapOf(shooter to BotIntent(firepower = 1.0, fireAssist = false)))
        update(mapOf(shooter to BotIntent())) // an order holds until the next one, so stop firing again
    }

    // The first turn that counts more than the maximum number of turns is the one after this many
    val quietTurns = maxInactivityTurns + 1

    context("STALE-001: Bots lose energy when no bullet has hit for too long").config(tags = setOf(Tag("STALE-001"))) {

        test("Negative: No bot loses energy before the turns are used up") {
            val battle = battle()
            battle.idle(quietTurns)

            participants.forEach { battle.energyOf(it.botId) shouldBe 100.0 }
        }

        test("Positive: Every bot then loses 1 energy in each turn") {
            val battle = battle()
            battle.idle(quietTurns)

            for (turn in 1..5) {
                battle.idle(1)
                participants.forEach { battle.energyOf(it.botId) shouldBe 100.0 - turn }
            }
        }

        test("Positive: A round between idle bots with 100 energy ends 100 turns later, and nobody survives the other") {
            val battle = battle()
            battle.idle(quietTurns + 99)
            participants.forEach { battle.energyOf(it.botId) shouldBe 1.0 }

            battle.roundEnded() shouldBe true
            battle.getResults().forEach { it.totalScore shouldBe 0.0 }
        }

        test("Positive: A bullet that hits a bot stops it, and the turns count from the start") {
            val battle = battle()
            battle.idle(quietTurns)
            battle.fireOnce()
            battle.energyOf(target) shouldBe 98.0

            do {
                val before = battle.energyOf(target)
                check(before > 50) { "The bullet did not hit" }
                battle.idle(1)
            } while (battle.energyOf(target) == before - 1) // the bullet takes more than that
            val afterHit = participants.associate { it.botId to battle.energyOf(it.botId) }

            // The turn of the hit is the first of the new count
            battle.idle(quietTurns - 1)
            afterHit.forEach { (id, energy) -> battle.energyOf(id) shouldBe energy }
            battle.idle(1)
            afterHit.forEach { (id, energy) -> battle.energyOf(id) shouldBe energy - 1 }
        }

        test("Negative: A bullet that misses does not start the count again") {
            val battle = battle(shooterDirection = 270.0)
            battle.idle(quietTurns - 40)
            battle.fireOnce()
            battle.idle(38) // the bullet reaches the wall after about 30 turns
            battle.update(emptyMap()).lastRound!!.lastTurn!!.bullets.size shouldBe 0
            battle.energyOf(shooter) shouldBe 98.0
            battle.energyOf(target) shouldBe 99.0
        }

        test("Negative: Moving and ramming do not start the count again") {
            val battle = battle(distance = 100.0)
            val ram = mapOf(shooter to BotIntent(targetSpeed = 8.0))
            repeat(quietTurns) { battle.update(ram) }
            val before = battle.energyOf(target)
            before shouldBeLessThan 100.0 // it has been rammed

            battle.update(ram)

            val rammed = 0.6
            battle.energyOf(target) shouldBe ((before - rammed - 1) plusOrMinus 1e-9)
        }

        test("Positive: A new round counts from the start") {
            val battle = battle()
            battle.idle(quietTurns + 1)
            battle.getBot(target)!!.energy = -1.0
            battle.roundEnded() shouldBe true

            battle.idle(quietTurns)

            participants.forEach { battle.energyOf(it.botId) shouldBe 100.0 }
        }
    }

    context("STALE-002: The round ends when no bot can fight").config(tags = setOf(Tag("STALE-002"))) {

        fun ModelUpdater.disable(ids: List<BotId>) = ids.forEach { getBot(it)!!.energy = 0.0 }

        test("Positive: The round ends at once when every bot is disabled, without a last survivor") {
            val battle = battle()
            battle.idle(1)
            battle.disable(listOf(shooter, target))

            battle.roundEnded() shouldBe true
            battle.getResults().forEach { it.totalScore shouldBe 0.0 }
        }

        test("Negative: The round goes on while one bot is not disabled") {
            val battle = battle()
            battle.idle(1)
            battle.disable(listOf(target))

            battle.roundEnded() shouldBe false
        }

        test("Negative: The round goes on while a bullet is in the air") {
            val battle = battle(shooterDirection = 270.0)
            battle.idle(40) // until the gun is cool
            battle.fireOnce()
            battle.disable(listOf(shooter, target))

            battle.roundEnded() shouldBe false
            var turns = 0
            while (!battle.roundEnded()) check(++turns < 60) { "The round did not end" }
        }
    }
})
