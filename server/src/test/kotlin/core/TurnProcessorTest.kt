@file:OptIn(io.kotest.common.ExperimentalKotest::class)

package core

import dev.robocode.tankroyale.server.core.*
import dev.robocode.tankroyale.server.event.BotDeathEvent
import dev.robocode.tankroyale.server.model.*
import dev.robocode.tankroyale.server.score.ScoreTracker
import dev.robocode.tankroyale.server.score.ScoreCalculator
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.Tag
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class TurnProcessorTest : FunSpec({
    tags(Tag("Unit"))

    val setup = GameSetup(
        arenaWidth = 800, arenaHeight = 600, maxNumberOfParticipants = 10,
        numberOfRounds = 10, maxInactivityTurns = 100, gunCoolingRate = 0.1,
        isArenaWidthLocked = true, isArenaHeightLocked = true, isMinNumberOfParticipantsLocked = true,
        isMaxNumberOfParticipantsLocked = true, isNumberOfRoundsLocked = true, isGunCoolingRateLocked = true,
        isMaxInactivityTurnsLocked = true, isTurnTimeoutLocked = true, isReadyTimeoutLocked = true
    )
    val botId1 = BotId(1)
    val botId2 = BotId(2)
    val participantId1 = ParticipantId(botId1)
    val participantId2 = ParticipantId(botId2)
    val participantIds = setOf(participantId1, participantId2)

    val gunEngine = GunEngine(setup)
    val collisionDetector = CollisionDetector(setup, participantIds)
    val scoreTracker = ScoreTracker(participantIds)
    val scoreCalculator = ScoreCalculator(participantIds, scoreTracker)

    val turnProcessor = TurnProcessor(
        setup, gunEngine, collisionDetector, scoreTracker, scoreCalculator, participantIds
    )

    context("GUN-001: A shot that costs all the energy").config(tags = setOf(Tag("GUN-001"))) {

        // Fires with all its energy at a bot that stands [distance] in front of it, while it asks to move
        fun fireWithAllEnergy(distance: Double, turns: Int, prepare: MutableBot.() -> Unit = {}): Pair<MutableBot, MutableSet<Bullet>> {
            val shooter = MutableBot(botId1, position = Point(100.0, 100.0), direction = 90.0, gunDirection = 0.0, radarDirection = 0.0)
            shooter.gunHeat = 0.0
            shooter.energy = 3.0
            shooter.prepare()
            val target = MutableBot(botId2, position = Point(100.0 + distance, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            val botsMap = mutableMapOf(botId1 to shooter, botId2 to target)
            val round = MutableRound(1)
            val bullets = mutableSetOf<Bullet>()
            repeat(turns) {
                val intents = mutableMapOf(botId1 to BotIntent(firepower = 3.0, targetSpeed = 8.0, stdOut = if (it == 0) "last shot" else null), botId2 to BotIntent())
                turnProcessor.processTurn(MutableTurn(it + 1), botsMap, intents, mutableMapOf(), round, bullets, 0)
            }
            return shooter to bullets
        }

        test("Positive: the bot is disabled in the turn it fires and does not move") {
            val (shooter, bullets) = fireWithAllEnergy(distance = 500.0, turns = 1)

            bullets shouldHaveSize 1
            shooter.energy shouldBe 0.0
            shooter.isDisabled shouldBe true
            shooter.y shouldBe 100.0
        }

        test("Positive: a bot that was moving and turning stands still, and its state says so") {
            listOf(1, 3).forEach { turns ->
                val (shooter, _) = fireWithAllEnergy(distance = 500.0, turns = turns) {
                    speed = 8.0
                    turnRate = 4.0
                    gunTurnRate = 20.0
                    radarTurnRate = 45.0
                    radarSpreadAngle = 45.0
                }

                shooter.y shouldBe 100.0
                shooter.speed shouldBe 0.0
                shooter.turnRate shouldBe 0.0
                shooter.gunTurnRate shouldBe 0.0
                shooter.radarTurnRate shouldBe 0.0
                shooter.radarSpreadAngle shouldBe 0.0
            }
        }

        test("Positive: the bot can act again when its bullet hits, and starts from a standstill") {
            var turns = 1
            while (fireWithAllEnergy(distance = 100.0, turns = turns).first.isDisabled) turns++

            val (atHit, _) = fireWithAllEnergy(distance = 100.0, turns = turns) { speed = 8.0 }
            atHit.isEnabled shouldBe true
            atHit.energy shouldBe 9.0
            atHit.y shouldBe 100.0

            val (afterHit, _) = fireWithAllEnergy(distance = 100.0, turns = turns + 1) { speed = 8.0 }
            afterHit.speed shouldBe 1.0
            afterHit.y shouldBe 101.0
        }

        test("Positive: what the bot writes with its last shot is shown once") {
            fireWithAllEnergy(distance = 500.0, turns = 1).first.stdOut shouldBe "last shot"
            fireWithAllEnergy(distance = 500.0, turns = 2).first.stdOut shouldBe null
        }
    }

    context("TR-SRV-PLN-001: Turn-step pipeline").config(tags = setOf(Tag("TR-SRV-PLN-001"))) {

        test("Positive: Normal turn — bots moving and scanning") {
            val bot1 = MutableBot(botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            val bot2 = MutableBot(botId2, position = Point(200.0, 100.0), direction = 180.0, gunDirection = 180.0, radarDirection = 180.0)
            
            val botsMap = mutableMapOf(botId1 to bot1, botId2 to bot2)
            val botIntentsMap = mutableMapOf(
                botId1 to BotIntent().apply { targetSpeed = 8.0 },
                botId2 to BotIntent().apply { targetSpeed = 8.0; rescan = true }
            )
            val botsCopies = mutableMapOf<BotId, MutableBot>()
            val round = MutableRound(1)
            val bullets = mutableSetOf<Bullet>()
            val turn = MutableTurn(1)
            
            val result = turnProcessor.processTurn(
                turn, botsMap, botIntentsMap, botsCopies, round, bullets, 0
            )
            
            // Bot 1 moves from 100 to 101
            bot1.x shouldBe 101.0
            bot1.speed shouldBe 1.0
            
            // Bot 2 moves from 200 to 199
            bot2.x shouldBe 199.0
            bot2.speed shouldBe 1.0
            
            // Bot 2 should have scanned Bot 1 (Bot 2 at (199, 100) facing West, Bot 1 at (101, 100))
            // Distance is 98. RADAR_RADIUS is 1200.
            turn.getEvents(botId2) shouldHaveSize 1
            // TODO: check for ScannedBotEvent specifically if needed
            
            result.inactivityCounter shouldBe 1
        }

        test("Positive: Fire gun — bullet created") {
            val bot1 = MutableBot(botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            bot1.gunHeat = 0.0
            val botsMap = mutableMapOf(botId1 to bot1)
            val botIntentsMap = mutableMapOf(
                botId1 to BotIntent().apply { firepower = 1.0 }
            )
            val botsCopies = mutableMapOf<BotId, MutableBot>()
            val round = MutableRound(1)
            val bullets = mutableSetOf<Bullet>()
            val turn = MutableTurn(1)
            
            turnProcessor.processTurn(
                turn, botsMap, botIntentsMap, botsCopies, round, bullets, 0
            )
            
            bullets shouldHaveSize 1
            bot1.energy shouldBe 99.0 // fired with power 1.0
            bot1.gunHeat shouldBe 1.2 - 0.1 // 1 + firepower/5, less the cooling of the turn
        }

        test("Negative: Disabled bot does not move") {
            val bot1 = MutableBot(botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            bot1.energy = 0.0
            
            val botsMap = mutableMapOf(botId1 to bot1)
            val botIntentsMap = mutableMapOf(
                botId1 to BotIntent().apply { targetSpeed = 8.0 }
            )
            val botsCopies = mutableMapOf<BotId, MutableBot>()
            val round = MutableRound(1)
            val bullets = mutableSetOf<Bullet>()
            val turn = MutableTurn(1)
            
            turnProcessor.processTurn(
                turn, botsMap, botIntentsMap, botsCopies, round, bullets, 0
            )
            
            bot1.x shouldBe 100.0 // no movement
            bot1.speed shouldBe 0.0
        }
        
        test("Positive: Inactivity damage applied") {
             val bot1 = MutableBot(botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
             val botsMap = mutableMapOf(botId1 to bot1)
             val botIntentsMap = mutableMapOf<BotId, BotIntent>()
             val botsCopies = mutableMapOf<BotId, MutableBot>()
             val round = MutableRound(1)
             val bullets = mutableSetOf<Bullet>()
             val turn = MutableTurn(1)
             
             // setup says maxInactivityTurns = 100. 
             // We pass inactivityCounter = 101.
             val result = turnProcessor.processTurn(
                 turn, botsMap, botIntentsMap, botsCopies, round, bullets, 101
             )
             
             bot1.energy shouldBe 99.9 // INACTIVITY_DAMAGE is 0.1
             result.inactivityCounter shouldBe 102
        }
        
        test("Positive: Round ends when only one bot left") {
            val bot1 = MutableBot(botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            val bot2 = MutableBot(botId2, position = Point(200.0, 100.0), direction = 180.0, gunDirection = 180.0, radarDirection = 180.0)
            bot2.energy = -1.0 // Bot 2 is dead
            
            val botsMap = mutableMapOf(botId1 to bot1, botId2 to bot2)
            val botIntentsMap = mutableMapOf<BotId, BotIntent>()
            val botsCopies = mutableMapOf<BotId, MutableBot>()
            val round = MutableRound(1)
            val bullets = mutableSetOf<Bullet>()
            val turn = MutableTurn(1)

            // Give bot 1 some score so it definitely wins
            scoreTracker.registerBulletHit(participantId1, participantId2, 10.0, false)
            
            val result = turnProcessor.processTurn(
                turn, botsMap, botIntentsMap, botsCopies, round, bullets, 0
            )
            
            result.roundOutcome shouldNotBe null
            result.roundOutcome?.winnerBotIds shouldBe listOf(botId1)
        }

        test("Positive: A defeated bot's death is delivered to every bot in the turn") {
            // A death event is a public bot event, and a public bot event fans out over the
            // turn's own bots. The turn starts empty and is only filled from the bots map at
            // the end of the pipeline, so emitting the death before that snapshot delivered it
            // to nobody -- neither the bot that died nor the ones still alive to see it.
            val deadBot = MutableBot(
                botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0,
                radarDirection = 0.0, energy = -1.0
            )
            val survivor = MutableBot(
                botId2, position = Point(500.0, 400.0), direction = 90.0, gunDirection = 90.0,
                radarDirection = 90.0, energy = 50.0
            )

            val botsMap = mutableMapOf(botId1 to deadBot, botId2 to survivor)
            val turn = MutableTurn(1)

            turnProcessor.processTurn(
                turn, botsMap, mutableMapOf(), mutableMapOf(), MutableRound(1), mutableSetOf(), 0
            )

            val deathsSeenBySurvivor = turn.getEvents(botId2).filterIsInstance<BotDeathEvent>()
            deathsSeenBySurvivor shouldHaveSize 1
            deathsSeenBySurvivor.first().victimId shouldBe botId1

            val deathsSeenByVictim = turn.getEvents(botId1).filterIsInstance<BotDeathEvent>()
            deathsSeenByVictim shouldHaveSize 1
            deathsSeenByVictim.first().victimId shouldBe botId1

            turn.observerEvents.filterIsInstance<BotDeathEvent>() shouldHaveSize 1
        }

        test("Negative: No death is reported when every bot survives the turn") {
            val bot1 = MutableBot(
                botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0,
                radarDirection = 0.0, energy = 50.0
            )
            val bot2 = MutableBot(
                botId2, position = Point(500.0, 400.0), direction = 90.0, gunDirection = 90.0,
                radarDirection = 90.0, energy = 50.0
            )

            val botsMap = mutableMapOf(botId1 to bot1, botId2 to bot2)
            val turn = MutableTurn(1)

            turnProcessor.processTurn(
                turn, botsMap, mutableMapOf(), mutableMapOf(), MutableRound(1), mutableSetOf(), 0
            )

            turn.getEvents(botId1).filterIsInstance<BotDeathEvent>() shouldHaveSize 0
            turn.getEvents(botId2).filterIsInstance<BotDeathEvent>() shouldHaveSize 0
            turn.observerEvents.filterIsInstance<BotDeathEvent>() shouldHaveSize 0
        }
    }
})
