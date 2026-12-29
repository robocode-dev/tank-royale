package dev.robocode.tankroyale.server.score

import dev.robocode.tankroyale.server.model.ParticipantId
import dev.robocode.tankroyale.server.rules.RAM_DAMAGE

/** Bot record that tracks damage and survival of a bot, and can calculate score. */
class ScoreAndDamage {

    private val bulletDamage = mutableMapOf<ParticipantId, Double>()
    private val ramHits = mutableMapOf<ParticipantId, Int>()
    // The damage that counts for the bonus, per enemy killed by this bot
    private val bulletKillDamage = mutableMapOf<ParticipantId, Double>()
    private val ramKillDamage = mutableMapOf<ParticipantId, Double>()

    /** The number of enemy bot deaths this bot survived. */
    var survivalCount: Int = 0
        private set

    /** The number of opposing bots counted for this bot's last-survivor bonus. */
    var lastSurvivorCount: Int = 0
        private set

    /** Clears all registered scores and damages when a new round is started. */
    fun clear() {
        bulletDamage.clear()
        ramHits.clear()
        bulletKillDamage.clear()
        ramKillDamage.clear()
        survivalCount = 0
        lastSurvivorCount = 0
    }

    /** The total bullet damage dealt by this bot to other bots. */
    fun getTotalBulletDamage() = bulletDamage.keys.sumOf { getBulletDamage(it) }

    /** The total ram damage dealt by this bot to other bots. */
    fun getTotalRamDamage() = ramHits.keys.sumOf { getRamHits(it) } * RAM_DAMAGE

    /** The total damage that counts for the bonus for the enemies this bot has killed by bullets. */
    fun getTotalBulletKillDamage() = bulletKillDamage.values.sum()

    /** The total damage that counts for the bonus for the enemies this bot has killed by ramming. */
    fun getTotalRamKillDamage() = ramKillDamage.values.sum()

    /**
     * Returns the bullet damage dealt by this bot to specific bot.
     * @param enemyId is the identifier of the specific enemy bot
     * @return the bullet damage dealt to a specific bot.
     */
    private fun getBulletDamage(enemyId: ParticipantId): Double = bulletDamage[enemyId] ?: 0.0

    /**
     * Returns the number of times ram damage has been dealt by this bot to specific bot.
     * @param enemyId is the identifier of the specific enemy bot
     * @return the ram count for a specific bot.
     */
    private fun getRamHits(enemyId: ParticipantId): Int = ramHits[enemyId] ?: 0

    /**
     * Returns the total damage dealt to a specific bot.
     * @param enemyId is the identifier of the specific enemy bot
     * @return the total damage dealt to the bot.
     */
    fun getTotalDamage(enemyId: ParticipantId): Double = getBulletDamage(enemyId) + getRamHits(enemyId) * RAM_DAMAGE

    /**
     * Adds bullet damage to a specific enemy bot.
     * @param enemyId is the identifier of the specific enemy bot
     * @param damage is the amount of damage that the enemy bot has received
     */
    fun addBulletDamage(enemyId: ParticipantId, damage: Double) {
        bulletDamage[enemyId] = getBulletDamage(enemyId) + damage
    }

    /**
     * Increment the number of ram hits to a specific bot or team.
     * @param id is the identifier of the bot/team.
     */
    fun incrementRamHit(id: ParticipantId) {
        ramHits[id] = getRamHits(id) + 1
    }

    /**
     * Increment the number of enemy bot deaths this bot survived.
     */
    fun incrementSurvivalCount() {
        survivalCount++
    }

    /**
     * Add the number of opposing bots counted for this bot's last-survivor bonus.
     * @param numberOfDeadEnemies is the number of dead bots that must be added to the last survivor count.
     */
    fun addLastSurvivorCount(numberOfDeadEnemies: Int) {
        lastSurvivorCount += numberOfDeadEnemies
    }

    /**
     * Registers an enemy bot killed by a bullet from this bot.
     * @param enemyId is the identifier of the enemy bot that was killed by this bot
     * @param damage is the damage that counts for the bonus
     */
    fun addBulletKill(enemyId: ParticipantId, damage: Double) {
        bulletKillDamage[enemyId] = damage
    }

    /**
     * Registers an enemy bot killed by ramming by this bot.
     * @param enemyId is the identifier of the enemy bot that was killed by this bot
     * @param damage is the damage that counts for the bonus
     */
    fun addRamKill(enemyId: ParticipantId, damage: Double) {
        ramKillDamage[enemyId] = damage
    }
}
