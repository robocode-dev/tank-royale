package core

import dev.robocode.tankroyale.server.core.*
import dev.robocode.tankroyale.server.event.*
import dev.robocode.tankroyale.server.model.*
import dev.robocode.tankroyale.server.score.ScoreCalculator
import dev.robocode.tankroyale.server.score.ScoreTracker
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe

/** Acceptance evidence for CAP-035: when a bullet hits, what it hits first, and where the events say it was. */
class BulletInFlightTest : FunSpec({

    val one = BotId(1)
    val two = BotId(2)
    val three = BotId(3)

    fun bot(id: BotId, x: Double, y: Double, direction: Double = 0.0, speed: Double = 0.0, energy: Double = 100.0) =
        MutableBot(id, position = Point(x, y), direction = direction, gunDirection = direction, radarDirection = direction, energy = energy)
            .also { it.speed = speed }

    // A bullet with firepower 3 moves 11 units per turn and takes 16 energy
    fun bullet(id: Int, owner: BotId, x: Double, y: Double, direction: Double, power: Double = 3.0, tick: Int = 0) =
        Bullet(BulletId(id), owner, power, direction, null, Point(x, y), tick)

    class Battle(vararg bots: MutableBot, val bullets: MutableSet<Bullet> = mutableSetOf()) {
        private val setup = GameSetup(
            arenaWidth = 1000, arenaHeight = 1000, maxNumberOfParticipants = 3,
            isArenaWidthLocked = true, isArenaHeightLocked = true, isMinNumberOfParticipantsLocked = true,
            isMaxNumberOfParticipantsLocked = true, isNumberOfRoundsLocked = true, isGunCoolingRateLocked = true,
            isMaxInactivityTurnsLocked = true, isTurnTimeoutLocked = true, isReadyTimeoutLocked = true,
        )
        private val participants = bots.map { ParticipantId(it.id) }.toSet()
        private val tracker = ScoreTracker(participants)
        private val processor = TurnProcessor(
            setup, GunEngine(setup), CollisionDetector(setup, participants), tracker, ScoreCalculator(participants, tracker), participants
        )
        private val round = MutableRound(1)
        private val arena = bots.associateBy { it.id }.toMutableMap()
        private var number = 0

        fun turn(vararg intents: Pair<BotId, BotIntent>): MutableTurn {
            val turn = MutableTurn(++number)
            val all = (arena.keys.associateWith { BotIntent() } + intents).toMutableMap()
            processor.processTurn(turn, arena, all, mutableMapOf(), round, bullets, 0)
            round.turns += turn
            return turn
        }
    }

    fun MutableTurn.botHits() = observerEvents.filterIsInstance<BulletHitBotEvent>()
    fun MutableTurn.bulletHits() = observerEvents.filterIsInstance<BulletHitBulletEvent>()
    fun MutableTurn.wallHits() = observerEvents.filterIsInstance<BulletHitWallEvent>()
    infix fun Bullet.shouldBeAt(point: Point) {
        position().x shouldBe (point.x plusOrMinus 1e-9)
        position().y shouldBe (point.y plusOrMinus 1e-9)
    }

    context("BULLET-001: a bullet hits in the step it has just made, before the bots move").config(tags = setOf(Tag("BULLET-001"))) {

        test("Positive: a fired bullet hits in the turn its step reaches the bot") {
            val shooter = bot(one, 100.0, 100.0).apply { gunHeat = 0.0 }
            val battle = Battle(shooter, bot(two, 145.0, 100.0)) // its edge is 27 units away, which takes 3 steps of 11

            val hits = (1..4).map { battle.turn(one to BotIntent(firepower = if (it == 1) 3.0 else 0.0)).botHits().size }

            hits shouldBe listOf(0, 0, 1, 0)
        }

        test("Positive: a fast bullet hits a bot close to the gun in the turn it is fired") {
            val shooter = bot(one, 100.0, 100.0).apply { gunHeat = 0.0 }
            val battle = Battle(shooter, bot(two, 137.0, 100.0)) // its edge is 19 units away, and the step is 19.7

            battle.turn(one to BotIntent(firepower = 0.1)).botHits() shouldHaveSize 1
        }

        test("Positive: the bot is hit where it stood before it moved") {
            val target = bot(two, 145.0, 112.0, direction = 90.0, speed = 8.0)
            val battle = Battle(bot(one, 700.0, 700.0), target, bullets = mutableSetOf(bullet(1, one, 122.0, 100.0, 0.0)))

            battle.turn(two to BotIntent(targetSpeed = 8.0)).botHits() shouldHaveSize 1
            target.y shouldBe (120.0 plusOrMinus 1e-9)
        }

        test("Negative: a new bullet does not hit another bullet that only its next step reaches") {
            val shooter = bot(one, 100.0, 100.0).apply { gunHeat = 0.0 }
            val battle = Battle(shooter, bot(two, 700.0, 100.0), bullets = mutableSetOf(bullet(99, two, 142.0, 100.0, 180.0)))

            battle.turn(one to BotIntent(firepower = 3.0)).bulletHits().shouldBeEmpty()
            battle.turn().bulletHits() shouldHaveSize 1
        }

        test("Negative: a bot that a bullet destroys does not move, and is not rammed") {
            val target = bot(two, 145.0, 100.0, direction = 90.0, speed = 8.0, energy = 10.0)
            val other = bot(three, 145.0, 62.0, direction = 90.0, speed = 8.0)
            val battle = Battle(bot(one, 700.0, 700.0), target, other, bullets = mutableSetOf(bullet(1, one, 122.0, 100.0, 0.0)))

            val turn = battle.turn(two to BotIntent(targetSpeed = 8.0), three to BotIntent(targetSpeed = 8.0))

            turn.botHits() shouldHaveSize 1
            target.y shouldBe 100.0
            turn.observerEvents.filterIsInstance<BotHitBotEvent>().shouldBeEmpty()
            other.y shouldBe (70.0 plusOrMinus 1e-9)
            other.energy shouldBe 100.0
        }

        test("Negative: a bot that a bullet leaves with 0 energy stands still") {
            val target = bot(two, 145.0, 100.0, direction = 90.0, speed = 8.0, energy = 16.0)
            val battle = Battle(bot(one, 700.0, 700.0), target, bullets = mutableSetOf(bullet(1, one, 122.0, 100.0, 0.0)))

            battle.turn(two to BotIntent(targetSpeed = 8.0))

            target.energy shouldBe 0.0
            target.y shouldBe 100.0
            target.speed shouldBe 0.0
        }
    }

    context("BULLET-001: what a bot sent for the turn counts, also when a bullet stops it").config(tags = setOf(Tag("BULLET-001"))) {

        listOf("destroys" to 10.0, "leaves with 0 energy" to 16.0).forEach { (what, energy) ->
            test("Positive: the team message and colour of a bot that a bullet $what come through") {
                val sender = bot(two, 145.0, 100.0, energy = energy)
                val battle = Battle(bot(one, 700.0, 700.0), sender, bot(three, 500.0, 500.0), bullets = mutableSetOf(bullet(1, one, 122.0, 100.0, 0.0)))

                val turn = battle.turn(two to BotIntent(teamMessages = listOf(TeamMessage("last order", "String", three)), bodyColor = "#FF0000"))

                turn.botHits() shouldHaveSize 1
                turn.getEvents(three).filterIsInstance<TeamMessageEvent>().map { it.message } shouldBe listOf("last order")
                sender.bodyColor shouldBe Color.from("#FF0000")
            }
        }

        test("Positive: the team message, colour and drawing of a bot that has no energy when the turn starts come through") {
            val sender = bot(two, 145.0, 100.0, speed = 8.0, energy = 0.0)
            val battle = Battle(bot(one, 700.0, 700.0), sender, bot(three, 500.0, 500.0))

            val turn = battle.turn(two to BotIntent(targetSpeed = 8.0, teamMessages = listOf(TeamMessage("help", "String", three)), bodyColor = "#FF0000", debugGraphics = "<svg/>"))

            turn.getEvents(three).filterIsInstance<TeamMessageEvent>().map { it.message } shouldBe listOf("help")
            sender.bodyColor shouldBe Color.from("#FF0000")
            sender.debugGraphics shouldBe "<svg/>"
            sender.x shouldBe 145.0
        }

        test("Negative: a destroyed bot does not come back when its own bullet hits in the same turn") {
            val target = bot(two, 145.0, 100.0, direction = 90.0, speed = 8.0, energy = 10.0)
            val battle = Battle(
                bot(one, 700.0, 700.0), target,
                bullets = linkedSetOf(bullet(1, one, 122.0, 100.0, 0.0), bullet(2, two, 677.0, 700.0, 0.0))
            )

            val turn = battle.turn(two to BotIntent(targetSpeed = 8.0))

            turn.botHits() shouldHaveSize 2
            target.isDead shouldBe true
            target.y shouldBe 100.0
        }
    }

    context("BULLET-002: a bot stops a bullet before another bullet or the wall does").config(tags = setOf(Tag("BULLET-002"))) {

        test("Positive: a bot's new bullet does not stop a bullet that has reached the bot") {
            val target = bot(two, 145.0, 100.0, direction = 180.0).apply { gunHeat = 0.0 }
            val battle = Battle(bot(one, 700.0, 700.0), target, bullets = mutableSetOf(bullet(99, one, 124.0, 100.0, 0.0)))

            val turn = battle.turn(two to BotIntent(firepower = 3.0)) // from 145 to 134, and the other from 124 to 135

            turn.botHits().map { it.victimId } shouldBe listOf(two)
            turn.bulletHits().shouldBeEmpty()
            battle.bullets.map { it.botId } shouldBe listOf(two)
        }

        test("Positive: a bullet that reaches a bot and passes the wall hits the bot") {
            val battle = Battle(bot(one, 700.0, 700.0), bot(two, 18.0, 18.0), bullets = mutableSetOf(bullet(1, one, 34.0, 8.0, 210.0, power = 0.1)))

            val turn = battle.turn()

            turn.botHits() shouldHaveSize 1
            turn.wallHits().shouldBeEmpty()
        }

        test("Positive: a bullet that reaches another bullet and passes the wall hits the bullet") {
            val battle = Battle(
                bot(one, 700.0, 700.0), bot(two, 800.0, 200.0),
                bullets = mutableSetOf(bullet(1, one, 8.0, 500.0, 180.0), bullet(2, two, 5.0, 495.0, 90.0))
            )

            val turn = battle.turn()

            turn.bulletHits() shouldHaveSize 1
            turn.wallHits().shouldBeEmpty()
            battle.bullets.shouldBeEmpty()
        }

        test("Negative: bullets that meet where no bot is still hit each other") {
            val battle = Battle(
                bot(one, 700.0, 700.0), bot(two, 800.0, 200.0),
                bullets = mutableSetOf(bullet(1, one, 300.0, 500.0, 0.0), bullet(2, two, 315.0, 500.0, 180.0))
            )

            battle.turn().bulletHits() shouldHaveSize 1
        }
    }

    context("BULLET-003: the events tell where the bullet was").config(tags = setOf(Tag("BULLET-003"))) {

        test("Positive: a bullet that hits a bot is where its step ended") {
            val battle = Battle(bot(one, 700.0, 700.0), bot(two, 145.0, 100.0), bullets = mutableSetOf(bullet(1, one, 100.0, 100.0, 0.0, tick = 2)))

            val hit = battle.turn().botHits().single()

            hit.bullet shouldBeAt Point(133.0, 100.0)
        }

        test("Negative: a bullet that was already inside the bot is where its step began") {
            val battle = Battle(bot(one, 700.0, 700.0), bot(two, 145.0, 100.0), bullets = mutableSetOf(bullet(1, one, 130.0, 100.0, 0.0)))

            battle.turn().botHits().single().bullet shouldBeAt Point(130.0, 100.0)
        }

        test("Positive: bullets that hit each other are where their steps began") {
            val battle = Battle(
                bot(one, 700.0, 700.0), bot(two, 800.0, 200.0),
                bullets = mutableSetOf(bullet(1, one, 300.0, 500.0, 0.0), bullet(2, two, 315.0, 500.0, 180.0))
            )

            val hit = battle.turn().bulletHits().single()

            setOf(hit.bullet, hit.hitBullet).sortedBy { it.id.value }.let { (first, second) ->
                first shouldBeAt Point(300.0, 500.0)
                second shouldBeAt Point(315.0, 500.0)
            }
        }

        test("Positive: a bullet that hits the wall is where its step ended") {
            val battle = Battle(bot(one, 700.0, 700.0), bot(two, 800.0, 200.0), bullets = mutableSetOf(bullet(1, one, 8.0, 500.0, 180.0)))

            battle.turn().wallHits().single().bullet shouldBeAt Point(-3.0, 500.0)
        }
    }
})
