@file:OptIn(io.kotest.common.ExperimentalKotest::class)

package core

import dev.robocode.tankroyale.server.core.GunEngine
import dev.robocode.tankroyale.server.model.*
import dev.robocode.tankroyale.server.rules.MAX_FIREPOWER
import dev.robocode.tankroyale.server.rules.MIN_FIREPOWER
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.Tag
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe

class GunEngineTest : FunSpec({
    tags(Tag("Unit"))

    val setup = GameSetup(
        gunCoolingRate = 0.1, maxNumberOfParticipants = 10,
        isArenaWidthLocked = true, isArenaHeightLocked = true, isMinNumberOfParticipantsLocked = true,
        isMaxNumberOfParticipantsLocked = true, isNumberOfRoundsLocked = true, isGunCoolingRateLocked = true,
        isMaxInactivityTurnsLocked = true, isTurnTimeoutLocked = true, isReadyTimeoutLocked = true
    )
    val botId1 = BotId(1)
    
    val engine = GunEngine(setup)

    context("TR-SRV-ENG-001: Gun firing").config(tags = setOf(Tag("TR-SRV-ENG-001"))) {

        test("Positive: Cold gun fires with sufficient energy") {
            val bot = MutableBot(botId1, position = Point(500.0, 500.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            bot.gunHeat = 0.0
            bot.energy = 100.0
            
            val intent = BotIntent(firepower = 1.0)
            val botsMap = mapOf(botId1 to bot)
            val botIntentsMap = mapOf(botId1 to intent)
            val botsCopies = mapOf(botId1 to bot.copy())
            val bullets = mutableSetOf<Bullet>()
            val turn = MutableTurn(1)

            val outcomes = engine.coolDownAndFireGuns(botsMap, botIntentsMap, botsCopies, null, bullets, turn)
            
            outcomes shouldHaveSize 1
            outcomes[0].firepower shouldBe 1.0
            bullets shouldHaveSize 1
            bot.gunHeat shouldBe 1.2 - 0.1 // 1 + 1.0 / 5, less the cooling of the turn
            bot.energy shouldBe 99.0
        }

        test("Negative: Hot gun does not fire") {
            val bot = MutableBot(botId1, position = Point(500.0, 500.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            bot.gunHeat = 0.5
            bot.energy = 100.0
            
            val intent = BotIntent(firepower = 1.0)
            val botsMap = mapOf(botId1 to bot)
            val botIntentsMap = mapOf(botId1 to intent)
            val botsCopies = mapOf(botId1 to bot.copy())
            val bullets = mutableSetOf<Bullet>()
            val turn = MutableTurn(1)

            val outcomes = engine.coolDownAndFireGuns(botsMap, botIntentsMap, botsCopies, null, bullets, turn)
            
            outcomes.shouldBeEmpty()
            bullets.shouldBeEmpty()
            bot.gunHeat shouldBe 0.4 // Cooled down by 0.1
            bot.energy shouldBe 100.0
        }

        test("Negative: Insufficient energy to fire") {
            val bot = MutableBot(botId1, position = Point(500.0, 500.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            bot.gunHeat = 0.0
            bot.energy = 0.5 // Energy is less than intent.firepower (1.0)
            
            val intent = BotIntent(firepower = 1.0)
            val botsMap = mapOf(botId1 to bot)
            val botIntentsMap = mapOf(botId1 to intent)
            val botsCopies = mapOf(botId1 to bot.copy())
            val bullets = mutableSetOf<Bullet>()
            val turn = MutableTurn(1)

            val outcomes = engine.coolDownAndFireGuns(botsMap, botIntentsMap, botsCopies, null, bullets, turn)
            
            outcomes.shouldBeEmpty()
            bullets.shouldBeEmpty()
            bot.energy shouldBe 0.5
        }
    }

    /** Runs one turn of the gun engine for [bot], which asks for [firepower]. */
    fun turn(bot: MutableBot, firepower: Double?, bullets: MutableSet<Bullet> = mutableSetOf()) =
        engine.coolDownAndFireGuns(
            mapOf(botId1 to bot), mapOf(botId1 to BotIntent(firepower = firepower)),
            mapOf(botId1 to bot.copy()), null, bullets, MutableTurn(1)
        )

    fun coolBot(energy: Double) =
        MutableBot(botId1, position = Point(500.0, 500.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            .also { it.gunHeat = 0.0; it.energy = energy }

    context("GUN-001: Limits of the firepower").config(tags = setOf(Tag("GUN-001"))) {

        listOf(3.01, 98.0, 1000.0, Double.POSITIVE_INFINITY).forEach { requested ->
            test("Positive: a firepower of $requested counts as 3 for the bullet, the energy and the gun heat") {
                val requestingBot = coolBot(energy = 100.0)
                val limitedBot = coolBot(energy = 100.0)
                val bullets = mutableSetOf<Bullet>()

                val outcomes = turn(requestingBot, requested, bullets)
                turn(limitedBot, MAX_FIREPOWER)

                outcomes shouldHaveSize 1
                outcomes[0].firepower shouldBe MAX_FIREPOWER
                bullets.single().power shouldBe MAX_FIREPOWER
                requestingBot.energy shouldBe 97.0
                requestingBot.gunHeat shouldBe limitedBot.gunHeat
            }
        }

        test("Positive: a bot with less energy than it asks for fires when it has the energy for 3") {
            val bot = coolBot(energy = 50.0)
            turn(bot, 98.0) shouldHaveSize 1
            bot.energy shouldBe 47.0
        }

        listOf(1e-9, 0.05, 0.0999).forEach { requested ->
            test("Positive: a firepower of $requested counts as 0.1") {
                val requestingBot = coolBot(energy = 100.0)
                val limitedBot = coolBot(energy = 100.0)
                val bullets = mutableSetOf<Bullet>()

                val outcomes = turn(requestingBot, requested, bullets)
                turn(limitedBot, MIN_FIREPOWER)

                outcomes shouldHaveSize 1
                bullets.single().power shouldBe MIN_FIREPOWER
                requestingBot.energy shouldBe 99.9
                requestingBot.gunHeat shouldBe limitedBot.gunHeat
            }
        }

        test("Positive: a firepower inside the limits is used as it is") {
            listOf(MIN_FIREPOWER, 1.7, MAX_FIREPOWER).forEach { requested ->
                val bot = coolBot(energy = 100.0)
                turn(bot, requested).single().bullet.power shouldBe requested
                bot.energy shouldBe 100.0 - requested
            }
        }

        listOf(null, 0.0, -0.05, -98.0, Double.NEGATIVE_INFINITY, Double.NaN).forEach { requested ->
            test("Negative: a firepower of $requested does not fire") {
                val bot = coolBot(energy = 100.0)
                val bullets = mutableSetOf<Bullet>()

                turn(bot, requested, bullets).shouldBeEmpty()

                bullets.shouldBeEmpty()
                bot.energy shouldBe 100.0
                bot.gunHeat shouldBe 0.0
            }
        }

        listOf(3.0 to 3.0, 3.0 to 98.0, 1.7 to 1.7, 0.1 to 0.05).forEach { (energy, requested) ->
            test("Positive: a bot with $energy energy that asks for $requested fires and has 0 energy left") {
                val bot = coolBot(energy)
                val bullets = mutableSetOf<Bullet>()

                turn(bot, requested, bullets) shouldHaveSize 1

                bullets.single().power shouldBe energy
                bot.energy shouldBe 0.0
                bot.isDisabled shouldBe true
            }
        }

        test("Negative: a bot with less energy than the limited firepower does not fire") {
            listOf(2.9 to 98.0, 0.99 to 1.0, 0.06 to 0.05).forEach { (energy, requested) ->
                val bot = coolBot(energy)
                turn(bot, requested).shouldBeEmpty()
                bot.energy shouldBe energy
            }
        }
    }

    context("GUN-002: Cooling in the turn the gun fires").config(tags = setOf(Tag("GUN-002"))) {

        test("Positive: the gun has cooled one turn when the turn it fired in ends") {
            val bot = coolBot(energy = 100.0)
            turn(bot, 1.0)
            bot.gunHeat shouldBe 1.2 - 0.1
        }

        // Measured in Classic Robocode with a gun cooling rate of 0.1
        listOf(1.0 to 13, 2.0 to 14, 3.0 to 16).forEach { (firepower, turnsInClassic) ->
            test("Positive: with firepower $firepower the next shot comes $turnsInClassic turns later, as in Classic Robocode") {
                val bot = coolBot(energy = 100.0)
                turn(bot, firepower) shouldHaveSize 1

                var turns = 1
                while (turn(bot, firepower).isEmpty()) turns++

                turns shouldBe turnsInClassic
            }
        }

        test("Negative: a gun that cools down to zero in a turn does not fire in that turn") {
            val bot = coolBot(energy = 100.0).also { it.gunHeat = 0.1 }

            turn(bot, 1.0).shouldBeEmpty()
            bot.gunHeat shouldBe 0.0
            turn(bot, 1.0) shouldHaveSize 1
        }

        test("Negative: a cool gun that does not fire stays at zero") {
            val bot = coolBot(energy = 100.0)
            turn(bot, null)
            bot.gunHeat shouldBe 0.0
        }
    }
})
