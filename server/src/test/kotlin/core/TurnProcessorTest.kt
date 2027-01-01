@file:OptIn(io.kotest.common.ExperimentalKotest::class)

package core

import dev.robocode.tankroyale.schema.TickEventForBot
import dev.robocode.tankroyale.server.mapper.TurnToTickEventForBotMapper
import dev.robocode.tankroyale.server.core.*
import dev.robocode.tankroyale.server.event.BotDeathEvent
import dev.robocode.tankroyale.server.event.ScannedBotEvent
import dev.robocode.tankroyale.server.model.*
import dev.robocode.tankroyale.server.score.ScoreTracker
import dev.robocode.tankroyale.server.score.ScoreCalculator
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.Tag
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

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

            val (beforeHit, _) = fireWithAllEnergy(distance = 100.0, turns = turns - 1) { speed = 8.0 }
            beforeHit.speed shouldBe 0.0
            beforeHit.y shouldBe 100.0

            // Bullets move before the bots, so the bot can move in the turn its bullet hits
            val (atHit, _) = fireWithAllEnergy(distance = 100.0, turns = turns) { speed = 8.0 }
            atHit.isEnabled shouldBe true
            atHit.energy shouldBe 9.0
            atHit.speed shouldBe 1.0
            atHit.y shouldBe 101.0
        }

        test("Positive: what the bot writes with its last shot is shown once") {
            fireWithAllEnergy(distance = 500.0, turns = 1).first.stdOut shouldBe "last shot"
            fireWithAllEnergy(distance = 500.0, turns = 2).first.stdOut shouldBe null
        }
    }

    context("MOVE-005: a bot turns before it moves").config(tags = setOf(Tag("MOVE-005"))) {

        // A bot makes one turn from the given speed. It heads for 180 degrees, so that no direction passes 0
        fun turnAndMove(speed: Double, targetSpeed: Double, turnRate: Double, x: Double = 400.0): MutableBot {
            val bot = MutableBot(botId1, position = Point(x, 300.0), direction = 180.0, gunDirection = 180.0, radarDirection = 180.0)
            bot.speed = speed
            val other = MutableBot(botId2, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            val intents = mutableMapOf(botId1 to BotIntent(targetSpeed = targetSpeed, turnRate = turnRate), botId2 to BotIntent())
            val round = MutableRound(1).apply { turns.add(MutableTurn(1)) }
            turnProcessor.processTurn(
                MutableTurn(2), mutableMapOf(botId1 to bot, botId2 to other), intents, mutableMapOf(), round, mutableSetOf(), 0,
            )
            return bot
        }

        test("Positive: the bot moves in the direction it turned to in the same turn") {
            listOf(8.0 to 4.0, 8.0 to -4.0, -8.0 to 4.0, 2.0 to 8.5).forEach { (speed, turnRate) ->
                val bot = turnAndMove(speed = speed, targetSpeed = speed, turnRate = turnRate)

                val angle = Math.toRadians(turnRate)
                bot.x shouldBe (400.0 - cos(angle) * speed plusOrMinus 1e-9)
                bot.y shouldBe (300.0 - sin(angle) * speed plusOrMinus 1e-9)
            }
        }

        test("Positive: the speed from before the turn limits how much the bot turns") {
            // Speeding up from a standstill, speeding up, and braking
            turnAndMove(speed = 0.0, targetSpeed = 8.0, turnRate = 45.0).turnRate shouldBe 10.0
            turnAndMove(speed = 4.0, targetSpeed = 8.0, turnRate = 45.0).turnRate shouldBe 7.0
            turnAndMove(speed = 8.0, targetSpeed = 0.0, turnRate = 45.0).turnRate shouldBe 4.0
        }

        test("Positive: the bot moves with its new speed") {
            turnAndMove(speed = 0.0, targetSpeed = 8.0, turnRate = 0.0).x shouldBe 399.0
            turnAndMove(speed = 8.0, targetSpeed = 0.0, turnRate = 0.0).x shouldBe 394.0
        }

        test("Negative: a bot that hits a wall has turned all the same") {
            val bot = turnAndMove(speed = 8.0, targetSpeed = 8.0, turnRate = 4.0, x = 20.0)

            bot.x shouldBe 18.0
            bot.y shouldBe (300.0 - 2.0 * tan(Math.toRadians(4.0)) plusOrMinus 1e-9)
            bot.direction shouldBe 184.0
            bot.speed shouldBe 0.0
        }
    }

    context("Turning the body, gun and radar") {

        // How far the parts of a bot turned in one turn, how far its radar scanned, and what its motors did
        data class Turned(
            val body: Double, val gun: Double, val radar: Double, val scanned: Double,
            val gunMotor: Double, val radarMotor: Double, val tick: TickEventForBot,
        )

        fun turn(
            body: Double, gun: Double, radar: Double,
            gunForBody: Boolean = false, radarForBody: Boolean = false, radarForGun: Boolean = false,
            speed: Double = 0.0, energy: Double = 100.0,
        ): Turned {
            // All parts start at 180 degrees, so that no direction passes 0
            val bot = MutableBot(botId1, position = Point(400.0, 300.0), direction = 180.0, gunDirection = 180.0, radarDirection = 180.0)
            bot.speed = speed
            bot.energy = energy
            bot.gunTurnMade = 5.0 // from the turn before
            bot.radarTurnMade = 7.0
            val other = MutableBot(botId2, position = Point(700.0, 500.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
            val intent = BotIntent(
                targetSpeed = speed, turnRate = body, gunTurnRate = gun, radarTurnRate = radar,
                adjustGunForBodyTurn = gunForBody, adjustRadarForBodyTurn = radarForBody, adjustRadarForGunTurn = radarForGun,
            )
            val turn = MutableTurn(1)
            turnProcessor.processTurn(
                turn, mutableMapOf(botId1 to bot, botId2 to other), mutableMapOf(botId1 to intent, botId2 to BotIntent()),
                mutableMapOf(), MutableRound(1), mutableSetOf(), 0,
            )
            return Turned(
                bot.direction - 180, bot.gunDirection - 180, bot.radarDirection - 180,
                bot.radarSpreadAngle, bot.gunTurnRate, bot.radarTurnRate,
                TurnToTickEventForBotMapper.map(1, turn.toTurn(), botId1, 1)!!,
            )
        }

        fun Turned.directions() = listOf(body, gun, radar)
        fun Turned.made() = listOf(tick.gunTurnMade, tick.radarTurnMade)

        context("TURN-001: carried by the part below, and turned by its own motor").config(tags = setOf(Tag("TURN-001"))) {

            // gun independent of body, radar independent of body, radar independent of gun
            val combinations = mapOf(
                Triple(false, false, false) to listOf(8.0, 18.0, 21.0),
                Triple(false, false, true) to listOf(8.0, 18.0, 11.0),
                Triple(false, true, false) to listOf(8.0, 18.0, 13.0),
                Triple(false, true, true) to listOf(8.0, 18.0, 3.0),
                Triple(true, false, false) to listOf(8.0, 10.0, 13.0),
                Triple(true, false, true) to listOf(8.0, 10.0, 11.0),
                Triple(true, true, false) to listOf(8.0, 10.0, 13.0), // the gun has already taken the body's turn away
                Triple(true, true, true) to listOf(8.0, 10.0, 3.0),
            )

            combinations.forEach { (flags, expected) ->
                val (gunForBody, radarForBody, radarForGun) = flags
                test("Positive: body 8, gun 10, radar 3 with gunForBody=$gunForBody, radarForBody=$radarForBody, radarForGun=$radarForGun") {
                    turn(8.0, 10.0, 3.0, gunForBody, radarForBody, radarForGun).directions() shouldBe expected
                    turn(-8.0, -10.0, -3.0, gunForBody, radarForBody, radarForGun).directions() shouldBe expected.map { -it }
                }
            }

            test("Positive: a radar that follows an independent gun stands still with it when only the body turns") {
                turn(10.0, 0.0, 0.0, gunForBody = true, radarForBody = true).directions() shouldBe listOf(10.0, 0.0, 0.0)
            }

            test("Positive: the turn rates in the bot's state are what the motors turned") {
                val turned = turn(8.0, 10.0, 3.0, gunForBody = true, radarForBody = true, radarForGun = true)
                turned.gunMotor shouldBe 2.0
                turned.radarMotor shouldBe -7.0
                turned.gun shouldBe turned.body + turned.gunMotor
                turned.radar shouldBe turned.gun + turned.radarMotor
            }
        }

        context("TURN-002: the compensation uses the motor").config(tags = setOf(Tag("TURN-002"))) {

            test("Positive: everything locked and turned the same way sweeps the radar 75 degrees") {
                val turned = turn(10.0, 20.0, 45.0)
                turned.directions() shouldBe listOf(10.0, 30.0, 75.0)
                turned.scanned shouldBe 75.0
            }

            test("Positive: an independent gun turns 30 degrees with the body and 10 against it") {
                turn(10.0, 30.0, 0.0, gunForBody = true).directions() shouldBe listOf(10.0, 30.0, 30.0)
                turn(10.0, -30.0, 0.0, gunForBody = true).directions() shouldBe listOf(10.0, -10.0, -10.0)
            }

            test("Positive: an independent gun without a turn of its own stands still") {
                turn(10.0, 0.0, 0.0, gunForBody = true).gun shouldBe 0.0
            }

            test("Positive: an independent radar turns up to 75 degrees with the body and gun, and 15 against them") {
                fun radar(rate: Double) = turn(10.0, 30.0, rate, gunForBody = true, radarForBody = true, radarForGun = true)
                radar(75.0).directions() shouldBe listOf(10.0, 30.0, 75.0)
                radar(75.0).scanned shouldBe 75.0
                radar(-75.0).directions() shouldBe listOf(10.0, 30.0, -15.0)
                radar(-75.0).scanned shouldBe -15.0
            }

            test("Positive: a request the motor can reach with the compensation is met exactly") {
                turn(10.0, 20.0, 45.0, gunForBody = true, radarForBody = true, radarForGun = true).directions() shouldBe listOf(10.0, 20.0, 45.0)
            }

            test("Positive: only the turn the body can make at its speed is compensated for") {
                turn(10.0, 0.0, 0.0, gunForBody = true, speed = 8.0).directions() shouldBe listOf(4.0, 0.0, 0.0)
            }

            test("Negative: a motor never turns more than its highest rate") {
                val turned = turn(100.0, 100.0, 100.0)
                turned.directions() shouldBe listOf(10.0, 30.0, 75.0)
                turned.gunMotor shouldBe 20.0
                turned.radarMotor shouldBe 45.0
            }

            test("Positive: a bot at the far end of the sweep is scanned") {
                // The radar turns from 0 to 75 degrees, and the other bot stands at 70 degrees
                val bot = MutableBot(botId1, position = Point(100.0, 100.0), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
                val other = MutableBot(botId2, position = Point(100.0 + 300 * cos(Math.toRadians(70.0)), 100.0 + 300 * sin(Math.toRadians(70.0))), direction = 0.0, gunDirection = 0.0, radarDirection = 0.0)
                val turn = MutableTurn(1)
                turnProcessor.processTurn(
                    turn, mutableMapOf(botId1 to bot, botId2 to other),
                    mutableMapOf(botId1 to BotIntent(turnRate = 10.0, gunTurnRate = 20.0, radarTurnRate = 45.0), botId2 to BotIntent()),
                    mutableMapOf(), MutableRound(1), mutableSetOf(), 0,
                )
                turn.getEvents(botId1).filterIsInstance<ScannedBotEvent>() shouldHaveSize 1
            }
        }

        context("TURN-005: the server tells how much of the requested turn it made").config(tags = setOf(Tag("TURN-005"))) {

            listOf(false, true).forEach { gunForBody -> listOf(false, true).forEach { radarForBody -> listOf(false, true).forEach { radarForGun ->
                test("Positive: all of a small turn is made with gunForBody=$gunForBody, radarForBody=$radarForBody, radarForGun=$radarForGun") {
                    turn(8.0, 10.0, 3.0, gunForBody, radarForBody, radarForGun).made() shouldBe listOf(10.0, 3.0)
                    turn(-8.0, -10.0, -3.0, gunForBody, radarForBody, radarForGun).made() shouldBe listOf(-10.0, -3.0)
                }
            } } }

            test("Positive: locked parts make what their motors can, whatever carries them") {
                turn(10.0, 45.0, 100.0).made() shouldBe listOf(20.0, 45.0)
                turn(-10.0, 45.0, 100.0).made() shouldBe listOf(20.0, 45.0)
            }

            test("Positive: independent parts make more with the parts below them than against them") {
                fun made(body: Double, gun: Double, radar: Double) =
                    turn(body, gun, radar, gunForBody = true, radarForBody = true, radarForGun = true).made()
                made(10.0, 45.0, 100.0) shouldBe listOf(30.0, 75.0)
                made(-10.0, 45.0, 100.0) shouldBe listOf(10.0, 55.0)
            }

            test("Negative: a part that is only carried, or only compensates, has made nothing") {
                turn(10.0, 0.0, 0.0).made() shouldBe listOf(0.0, 0.0)
                turn(10.0, 0.0, 0.0, gunForBody = true, radarForBody = true, radarForGun = true).made() shouldBe listOf(0.0, 0.0)
            }

            test("Negative: a disabled bot makes no turn") {
                turn(10.0, 45.0, 100.0, energy = 0.0).made() shouldBe listOf(0.0, 0.0)
            }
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
             
             bot1.energy shouldBe 99.0 // INACTIVITY_DAMAGE is 1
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
