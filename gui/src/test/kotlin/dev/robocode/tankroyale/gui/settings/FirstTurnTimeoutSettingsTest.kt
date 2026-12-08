package dev.robocode.tankroyale.gui.settings

import io.kotest.core.Tag
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class FirstTurnTimeoutSettingsTest : StringSpec({
    tags(Tag("Unit"))

    fun setup(turnTimeout: Int, firstTurnTimeout: Int?) = MutableGameSetup(
        gameType = "classic",
        arenaWidth = 800,
        isArenaWidthLocked = false,
        arenaHeight = 600,
        isArenaHeightLocked = false,
        minNumberOfParticipants = 2,
        isMinNumberOfParticipantsLocked = false,
        maxNumberOfParticipants = null,
        isMaxNumberOfParticipantsLocked = false,
        numberOfRounds = 10,
        isNumberOfRoundsLocked = false,
        gunCoolingRate = 0.1,
        isGunCoolingRateLocked = false,
        maxInactivityTurns = 450,
        isMaxInactivityTurnsLocked = false,
        turnTimeout = turnTimeout,
        isTurnTimeoutLocked = false,
        readyTimeout = 10_000_000,
        isReadyTimeoutLocked = false,
        defaultTurnsPerSecond = 30,
        firstTurnTimeout = firstTurnTimeout,
    )

    "a setup saved with a turn timeout above the preset's first-turn timeout gets a first turn as long as its turns" {
        // A setup saved before the first-turn timeout existed keeps the preset's 300 ms beside its own turn timeout
        val saved = setup(turnTimeout = 500_000, firstTurnTimeout = 300_000)
        saved.keepFirstTurnTimeoutAtLeastTurnTimeout()
        saved.firstTurnTimeout shouldBe 500_000
    }

    "a first-turn timeout at or above the turn timeout is kept" {
        val longer = setup(turnTimeout = 30_000, firstTurnTimeout = 300_000)
        longer.keepFirstTurnTimeoutAtLeastTurnTimeout()
        longer.firstTurnTimeout shouldBe 300_000

        val equal = setup(turnTimeout = 30_000, firstTurnTimeout = 30_000)
        equal.keepFirstTurnTimeoutAtLeastTurnTimeout()
        equal.firstTurnTimeout shouldBe 30_000
    }

    "loading saved settings raises a saved first turn that is shorter than the saved turn timeout" {
        // Saved before the first-turn timeout existed: only the turn timeout is in the file
        val loaded = gameSetupsFromSaved(mapOf("classic.turnTimeout" to "500000"))
        loaded["classic"]?.turnTimeout shouldBe 500_000
        loaded["classic"]?.firstTurnTimeout shouldBe 500_000
    }

    "loading saved settings keeps a saved first turn that is at least the saved turn timeout" {
        val loaded = gameSetupsFromSaved(mapOf("classic.turnTimeout" to "30000", "classic.firstTurnTimeout" to "400000"))
        loaded["classic"]?.firstTurnTimeout shouldBe 400_000
    }

    "an absent first-turn timeout stays absent, so the server fills it in" {
        val absent = setup(turnTimeout = 500_000, firstTurnTimeout = null)
        absent.keepFirstTurnTimeoutAtLeastTurnTimeout()
        absent.firstTurnTimeout shouldBe null
    }
})
