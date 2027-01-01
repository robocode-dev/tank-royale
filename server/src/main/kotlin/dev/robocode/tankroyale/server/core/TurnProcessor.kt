package dev.robocode.tankroyale.server.core

import dev.robocode.tankroyale.server.event.*
import dev.robocode.tankroyale.server.model.*
import dev.robocode.tankroyale.server.rules.*
import dev.robocode.tankroyale.server.score.ScoreTracker
import dev.robocode.tankroyale.server.score.ScoreCalculator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure turn-step pipeline logic.
 * Encapsulates the sequential physics and scoring logic for a single turn.
 */
class TurnProcessor(
    private val setup: GameSetup,
    private val gunEngine: GunEngine,
    private val collisionDetector: CollisionDetector,
    private val scoreTracker: ScoreTracker,
    private val scoreCalculator: ScoreCalculator,
    private val participantIds: Set<ParticipantId>,
    private val teamLeaderIds: Set<BotId> = emptySet(),
) {
    /**
     * Data class representing the outcome of a turn.
     */
    data class TurnResult(
        val inactivityCounter: Int,
        val roundOutcome: RoundOutcome?
    )

    /**
     * Data class representing the outcome of a round.
     */
    data class RoundOutcome(
        val gameEnded: Boolean,
        val scores: List<Score>,
        val winnerBotIds: List<BotId>,
    )

    /**
     * Processes a single turn.
     * @param turn current mutable turn to update.
     * @param botsMap current map of bots.
     * @param botIntentsMap current map of bot intents.
     * @param botsCopies copies of bots from the previous turn.
     * @param round current mutable round.
     * @param bullets current set of bullets.
     * @param inactivityCounter current inactivity counter.
     * @return the result of the turn processing.
     */
    fun processTurn(
        turn: MutableTurn,
        botsMap: MutableMap<BotId, MutableBot>,
        botIntentsMap: MutableMap<BotId, BotIntent>,
        botsCopies: MutableMap<BotId, MutableBot>,
        round: MutableRound,
        bullets: MutableSet<Bullet>,
        inactivityCounter: Int
    ): TurnResult {
        var currentInactivityCounter = inactivityCounter

        deepCopyBots(botsMap, botsCopies)

        // ── Physics pipeline (sequential — each step mutates state for the next) ───
        gunEngine.coolDownAndFireGuns(botsMap, botIntentsMap, botsCopies, round, bullets, turn)
        // Bullets move before the bots, and hit a bot where it stood at the end of the last turn
        val newBullets = updateBulletPositions(bullets)
        bullets.clear()
        bullets.addAll(newBullets)

        val bulletPhaseResult = collisionDetector.checkAndHandleBulletHits(bullets, botsMap, turn)
        bulletPhaseResult.scoringRecords.forEach {
            scoreTracker.registerBulletHit(it.shooterParticipantId, it.victimParticipantId, it.damage, it.isKilled)
        }
        // A wall comes last, so a bullet that reaches a bot and the wall in the same step hits the bot
        collisionDetector.checkAndHandleBulletWallCollisions(bullets, turn)

        executeBotIntents(botsMap, botIntentsMap, turn)
        collisionDetector.checkAndHandleBotWallCollisions(botsMap, botsCopies, round, turn)

        val botCollisionResult = collisionDetector.checkAndHandleBotCollisions(botsMap, round, turn)
        botCollisionResult.scoringRecords.forEach {
            scoreTracker.registerRamHit(it.rammerParticipantId, it.victimParticipantId, it.isKilled)
        }

        collisionDetector.constrainBotPositions(botsMap, botsCopies)

        // ── Post-physics detect → apply (ordered: damage affects subsequent checks) ─
        if (bulletPhaseResult.hitResults.bulletHitBots.isNotEmpty()) currentInactivityCounter = 0

        val inactive = isInactive(currentInactivityCounter)
        currentInactivityCounter = applyInactivity(inactive, currentInactivityCounter, botsMap)

        applyTeamLeaderDeaths(botsMap) // after all damage, and before bots without energy are found

        val disabledBotIds = detectDisabledBotIds(botsMap)
        applyDisabledBots(disabledBotIds, botIntentsMap)

        val defeatedParticipants = detectDefeatedParticipants(botsMap)
        registerDefeatedBotScores(defeatedParticipants)

        checkAndHandleScans(turn, botsMap, botIntentsMap, botsCopies)

        val roundOutcome = computeRoundOutcome(round, botsMap, bullets)

        // ── Snapshot + terminal state ──────────────────────────────────────────────
        turn.copyBots(botsMap.values)
        turn.copyBullets(bullets)

        // Must follow copyBots: a public bot event fans out over the turn's bots, and each turn
        // starts with none, so emitting before the snapshot delivers the death to nobody. The
        // snapshot still holds the dead bots, so a bot also receives its own death.
        emitDeathEvents(defeatedParticipants, turn)

        botsMap.values.removeIf(IBot::isDead)

        return TurnResult(currentInactivityCounter, roundOutcome)
    }

    private fun deepCopyBots(botsMap: Map<BotId, MutableBot>, botsCopies: MutableMap<BotId, MutableBot>) {
        botsMap.forEach {
            botsCopies[it.key] = deepCopy(it.value)
        }
    }

    private fun deepCopy(bot: MutableBot) = MutableBot(
        id = bot.id,
        isDroid = bot.isDroid,
        position = Point(bot.x, bot.y),
        direction = bot.direction,
        gunDirection = bot.gunDirection,
        radarDirection = bot.radarDirection,
    )

    /** Execute bot intents for all bots that are not disabled. A disabled bot stands still. */
    private fun executeBotIntents(
        botsMap: Map<BotId, MutableBot>,
        botIntentsMap: Map<BotId, BotIntent>,
        turn: MutableTurn
    ) {
        botsMap.values.forEach { bot ->
            if (bot.isEnabled) {
                executeBotIntent(bot, botIntentsMap, turn)
            } else {
                standStill(bot)
                botIntentsMap[bot.id]?.let { transferOutput(bot, it) }
            }
        }
    }

    /** Clears the speed and the turn rates, so that they do not tell of a movement that has ended. */
    private fun standStill(bot: MutableBot) {
        bot.speed = 0.0
        bot.turnRate = 0.0
        bot.gunTurnRate = 0.0
        bot.radarTurnRate = 0.0
        bot.gunTurnMade = 0.0
        bot.radarTurnMade = 0.0
        bot.radarSpreadAngle = 0.0
    }

    /** Transfers one-shot std streams from the intent to the bot, then clears them. */
    private fun transferOutput(bot: MutableBot, intent: BotIntent) {
        bot.stdOut = intent.stdOut
        bot.stdErr = intent.stdErr
        intent.stdOut = null
        intent.stdErr = null
    }

    /**
     * Executes the bot states intent.
     * @param bot is the bot top execute the bot intent for.
     */
    private fun executeBotIntent(bot: MutableBot, botIntentsMap: Map<BotId, BotIntent>, turn: MutableTurn) {
        botIntentsMap[bot.id]?.apply {
            // The bot turns before it moves, so the speed it had limits the turn, and it moves in its new direction
            updateBotTurnRatesAndDirections(bot, this)

            bot.speed = calcNewBotSpeed(bot.speed, targetSpeed ?: 0.0)
            bot.moveToNewPosition()

            updateBotColors(bot, this)
            updateDebugGraphics(bot, this)

            transferOutput(bot, this)
            processTeamMessages(bot, this, turn)
        }
    }

    /** Updates bullet positions */
    private fun updateBulletPositions(bullets: Set<Bullet>): Set<Bullet> {
        return bullets.map { it.copy(tick = it.tick + 1) }.toSet()
    }

    /** Pure: checks whether bots have been collectively inactive long enough to take damage. */
    private fun isInactive(inactivityCounter: Int): Boolean = inactivityCounter > setup.maxInactivityTurns

    /** Apply: increments inactivity counter and, if inactive, applies damage to all bots. */
    private fun applyInactivity(inactive: Boolean, inactivityCounter: Int, botsMap: Map<BotId, MutableBot>): Int {
        val newInactivityCounter = inactivityCounter + 1
        if (inactive) {
            botsMap.values.forEach { it.applyDamage(INACTIVITY_DAMAGE) }
        }
        return newInactivityCounter
    }

    /**
     * Apply: takes energy from the teammates of each team leader that was destroyed in this turn. The loss does not
     * destroy a teammate, but can leave it with no energy. Destroyed bots are gone from the next turn, so a leader's
     * death counts once.
     */
    private fun applyTeamLeaderDeaths(botsMap: Map<BotId, MutableBot>) {
        teamLeaderIds.mapNotNull { botsMap[it] }.filter { it.isDead }.forEach { leader ->
            leader.teammateIds.mapNotNull { botsMap[it] }.filter { it.isAlive }.forEach { teammate ->
                teammate.applyDamage(minOf(TEAM_LEADER_DEATH_ENERGY_LOSS, teammate.energy))
            }
        }
    }

    /** Pure: returns the IDs of bots that are currently disabled (energy ≈ 0). */
    private fun detectDisabledBotIds(botsMap: Map<BotId, MutableBot>): Set<BotId> =
        botsMap.values.filter { it.isDisabled }.map { it.id }.toSet()

    /** Apply: disables movement intents for the given bot IDs. */
    private fun applyDisabledBots(disabledBotIds: Set<BotId>, botIntentsMap: Map<BotId, BotIntent>) {
        disabledBotIds.forEach { botId -> botIntentsMap[botId]?.disableMovement() }
    }

    /** Pure: returns participant IDs of bots that have been defeated (isDead). */
    private fun detectDefeatedParticipants(botsMap: Map<BotId, MutableBot>): Set<ParticipantId> =
        botsMap.values.filter { it.isDead }
            .map { bot -> participantIds.first { it.botId == bot.id } }
            .toSet()

    /** Apply: registers the deaths for scoring. */
    private fun registerDefeatedBotScores(deadParticipantIds: Set<ParticipantId>) {
        scoreTracker.registerDeaths(deadParticipantIds)
    }

    /** Apply: emits a death event to every bot in the turn, and to the observers. */
    private fun emitDeathEvents(deadParticipantIds: Set<ParticipantId>, turn: MutableTurn) {
        deadParticipantIds.forEach {
            val botDeathEvent = BotDeathEvent(turn.turnNumber, it.botId)
            turn.addPublicBotEvent(botDeathEvent)
            turn.addObserverEvent(botDeathEvent)
        }
    }

    /** Checks the scan field for scanned bots. */
    private fun checkAndHandleScans(
        turn: MutableTurn,
        botsMap: Map<BotId, MutableBot>,
        botIntentsMap: Map<BotId, BotIntent>,
        botsCopies: Map<BotId, MutableBot>
    ) {
        val bots = botsMap.values.toList()
        for (i in bots.indices) {
            val scanningBot = bots[i]

            if (scanningBot.isDroid || scanningBot.isDead) continue

            val (startAngle, endAngle) = getScanAngles(scanningBot)

            for (j in bots.indices) {
                if (i != j) {
                    val botBeingScanned = bots[j]
                    if (botBeingScanned.isDead) continue
                    if (isBotScanned(scanningBot, botBeingScanned, startAngle, endAngle, botsMap, botIntentsMap, botsCopies)) {
                        handleScannedBot(turn, scanningBot, botBeingScanned)
                    }
                }
            }
        }
    }

    /**
     * Handle scanned bot.
     * @param scanningBot the bot scanning an opponent bot.
     * @param botBeingScanned the bot being scanned.
     */
    private fun handleScannedBot(turn: MutableTurn, scanningBot: MutableBot, botBeingScanned: IBot) {
        createAndAddScannedBotEventToTurn(turn, scanningBot.id, botBeingScanned)
    }

    /**
     * Checks if a bot is scanning another bot.
     * @param scanningBot is the bot performing the scanning.
     * @param scannedBot is the bot exposed for scanning.
     * @param scanStartAngle is the start angle of the scan arc.
     * @param scanEndAngle is the end angle of the scan arc.
     * @return `true` if the scannedBot was scanned; `false` otherwise.
     */
    private fun isBotScanned(
        scanningBot: IBot,
        scannedBot: IBot,
        scanStartAngle: Double,
        scanEndAngle: Double,
        botsMap: Map<BotId, MutableBot>,
        botIntentsMap: Map<BotId, BotIntent>,
        botsCopies: Map<BotId, MutableBot>
    ) = isScanningOrMoving(scanningBot.id, botsMap, botIntentsMap, botsCopies) &&
            if (scanStartAngle == scanEndAngle) {
                // For a single angle, the scan is a line segment from the scanner out to the radar radius.
                val endX = scanningBot.x + cos(Math.toRadians(scanStartAngle)) * RADAR_RADIUS
                val endY = scanningBot.y + sin(Math.toRadians(scanStartAngle)) * RADAR_RADIUS
                isLineIntersectingCircle(
                    Line(scanningBot.x, scanningBot.y, endX, endY),
                    scannedBot.position,
                    BOT_BOUNDING_CIRCLE_RADIUS
                )
            } else {
                isCircleIntersectingCircleSector(
                    scannedBot.position, BOT_BOUNDING_CIRCLE_RADIUS,
                    scanningBot.position, RADAR_RADIUS,
                    scanStartAngle, scanEndAngle
                )
            }

    /**
     * Checks if a bot is scanning, meaning that it must be either rescanning or moving.
     * @param botId is the id of the bot.
     * @return `true` if the bot is scanning; `false` otherwise.
     */
    private fun isScanningOrMoving(
        botId: BotId,
        botsMap: Map<BotId, MutableBot>,
        botIntentsMap: Map<BotId, BotIntent>,
        botsCopies: Map<BotId, MutableBot>
    ): Boolean {
        return isRescanning(botId, botIntentsMap) || isMoving(botId, botsMap, botsCopies)
    }

    /**
     * Checks if a bot is rescanning.
     * @param botId is the id of the bot.
     * @return `true` if the bot is scanning; `false` otherwise.
     */
    private fun isRescanning(botId: BotId, botIntentsMap: Map<BotId, BotIntent>): Boolean {
        return botIntentsMap[botId]?.rescan ?: false
    }

    /**
     * Checks if a bot is moving, meaning that the x,y position or a direction has changed.
     * @param botId is the id of the bot.
     * @return `true` if the bot is moving; `false` otherwise.
     */
    private fun isMoving(botId: BotId, botsMap: Map<BotId, MutableBot>, botsCopies: Map<BotId, MutableBot>): Boolean {
        val currentState = botsMap[botId]!!
        val previousState = botsCopies[botId]!!

        return currentState.x != previousState.x
                || currentState.y != previousState.y
                || currentState.direction != previousState.direction
                || currentState.gunDirection != previousState.gunDirection
                || currentState.radarDirection != previousState.radarDirection
    }

    /**
     * Creates and adds scanned-bot-events to the turn.
     * @param scanningBotId is the id of the bot performing the scanning.
     * @param scannedBot is the bot exposed for scanning.
     */
    private fun createAndAddScannedBotEventToTurn(turn: MutableTurn, scanningBotId: BotId, scannedBot: IBot) {
        val scannedBotEvent = ScannedBotEvent(
            turn.turnNumber,
            scanningBotId,
            scannedBot.id,
            scannedBot.energy,
            scannedBot.x,
            scannedBot.y,
            scannedBot.direction,
            scannedBot.speed
        )
        turn.addPrivateBotEvent(scanningBotId, scannedBotEvent)
        turn.addObserverEvent(scannedBotEvent)
    }

    /**
     * Returns the scan angles for a bot.
     * @param bot is the bot.
     * @return a pair of doubles, where the first double is the start angle, and the second double is the end angle.
     */
    private fun getScanAngles(bot: IBot): Pair<Double, Double> {
        val spreadAngle = bot.radarSpreadAngle
        val absSpreadAngle = abs(spreadAngle)

        // Always use the radar direction as the reference point
        val radarDirection = bot.radarDirection

        // Calculate start and end based on the sign of the spread angle
        val (startAngle, endAngle) = if (spreadAngle >= 0) {
            Pair(
                normalizeAbsoluteDegrees(radarDirection - absSpreadAngle),
                radarDirection
            )
        } else {
            Pair(
                radarDirection,
                normalizeAbsoluteDegrees(radarDirection + absSpreadAngle)
            )
        }

        return Pair(startAngle, endAngle)
    }

    /**
     * Returns the outcome of the round if the round is over; `null` if still in progress.
     * Pure: reads state only — no mutations to [round], [gameState], or [accumulatedScoreCalculator].
     */
    private fun computeRoundOutcome(round: MutableRound, botsMap: Map<BotId, MutableBot>, bullets: Set<Bullet>): RoundOutcome? {
        if (!isRoundOver(botsMap, bullets)) return null
        val scores = scoreCalculator.getScores()
        val winnerBotIds = scores.filter { it.rank == 1 }.map { it.participantId.botId }
        return RoundOutcome(
            gameEnded = round.roundNumber >= setup.numberOfRounds,
            scores = scores,
            winnerBotIds = winnerBotIds,
        )
    }

    private fun isRoundOver(botsMap: Map<BotId, MutableBot>, bullets: Set<Bullet>) = run {
        // distinctBy(id) is necessary to take account for both bots and teams
        val aliveBotsOrTeams = getBotsOrTeams(botsMap, MutableBot::isAlive).distinctBy { it.id }
        val aliveCount = aliveBotsOrTeams.count()
        if (aliveCount <= 1) {
            true
        } else {
            if (bullets.size > 0) {
                false
            } else {
                // When no bullets or functioning bots remain, the round ends immediately as a draw to speed things up.
                // A team can go on as long as one of its bots is not disabled.
                botsMap.values.none { it.isEnabled }
            }
        }
    }

    private fun getBotsOrTeams(botsMap: Map<BotId, MutableBot>, filter: (MutableBot) -> Boolean): Collection<ParticipantId> {
        val botIds = botsMap.values.filter { filter.invoke(it) }.map { it.id }

        return participantIds.filter { botIds.contains(it.botId) }.distinct()
    }

    private fun processTeamMessages(bot: MutableBot, intent: BotIntent, turn: MutableTurn) {
        val teamMessages = intent.teamMessages ?: return
        for (msg in teamMessages) {
            if (msg.receiverId != null) {
                turn.addPrivateBotEvent(
                    msg.receiverId, TeamMessageEvent(turn.turnNumber, msg.message, msg.messageType, bot.id)
                )
            } else {
                bot.teammateIds.forEach { teammateId ->
                    turn.addPrivateBotEvent(
                        teammateId, TeamMessageEvent(turn.turnNumber, msg.message, msg.messageType, bot.id)
                    )
                }
            }
        }
        intent.teamMessages = null
    }

    /**
     * Turns the body, gun and radar (ADR-068). Each part turns by what the part below carries it plus what its own motor
     * turns. A part that is independent compensates with its motor, so the compensation counts in what the motor can turn.
     */
    private fun updateBotTurnRatesAndDirections(bot: MutableBot, intent: BotIntent) {
        val gunIgnoresBody = intent.adjustGunForBodyTurn == true
        val radarIgnoresBody = intent.adjustRadarForBodyTurn == true
        val radarIgnoresGun = intent.adjustRadarForGunTurn == true

        val bodyMotor = limitTurnRate(intent.turnRate ?: 0.0, bot.speed)

        val gunCompensation = if (gunIgnoresBody) -bodyMotor else 0.0
        val gunMotor = limitGunTurnRate((intent.gunTurnRate ?: 0.0) + gunCompensation)

        // A radar that follows an independent gun is not carried by the body, so there is nothing more to compensate for
        val isBodyTurnLeft = radarIgnoresGun || !gunIgnoresBody
        val radarCompensation = (if (radarIgnoresGun) -gunMotor else 0.0) +
                (if (radarIgnoresBody && isBodyTurnLeft) -bodyMotor else 0.0)
        val radarMotor = limitRadarTurnRate((intent.radarTurnRate ?: 0.0) + radarCompensation)

        val gunTurn = bodyMotor + gunMotor
        val radarTurn = gunTurn + radarMotor

        bot.turnRate = bodyMotor
        bot.gunTurnRate = gunMotor
        bot.radarTurnRate = radarMotor

        bot.gunTurnMade = gunMotor - gunCompensation
        bot.radarTurnMade = radarMotor - radarCompensation

        bot.direction = normalizeAbsoluteDegrees(bot.direction + bodyMotor)
        bot.gunDirection = normalizeAbsoluteDegrees(bot.gunDirection + gunTurn)
        bot.radarDirection = normalizeAbsoluteDegrees(bot.radarDirection + radarTurn)
        bot.radarSpreadAngle = radarTurn
    }

    private fun updateBotColors(bot: MutableBot, intent: BotIntent) {
        bot.apply {
            bodyColor = fromColor(intent.bodyColor)
            turretColor = fromColor(intent.turretColor)
            radarColor = fromColor(intent.radarColor)
            bulletColor = fromColor(intent.bulletColor)
            scanColor = fromColor(intent.scanColor)
            tracksColor = fromColor(intent.tracksColor)
            gunColor = fromColor(intent.gunColor)
        }
    }

    private fun updateDebugGraphics(bot: MutableBot, intent: BotIntent) {
        bot.debugGraphics = intent.debugGraphics
    }

    private fun fromColor(color: String?) = color?.let { Color.from(it) }
}
