package rules

import dev.robocode.tankroyale.server.rules.calcNewBotSpeed
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe

/** How fast a bot speeds up and brakes (MOVE-001). */
class BotSpeedTest : FunSpec({
    tags(Tag("Unit"))

    /** The speeds in the coming turns when the bot keeps asking for the same target speed. */
    fun speeds(speed: Double, targetSpeed: Double, turns: Int) =
        generateSequence(speed) { calcNewBotSpeed(it, targetSpeed) }.drop(1).take(turns).toList()

    test("MOVE-001 Positive: a bot speeds up by 1 per turn to the target speed") {
        speeds(0.0, 8.0, 9) shouldContainExactly listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 8.0)
        speeds(0.0, -3.0, 4) shouldContainExactly listOf(-1.0, -2.0, -3.0, -3.0)
        speeds(2.0, 2.5, 2) shouldContainExactly listOf(2.5, 2.5)
        speeds(7.5, 20.0, 2) shouldContainExactly listOf(8.0, 8.0)
    }

    test("MOVE-001 Positive: a bot brakes by 2 per turn to the target speed") {
        speeds(8.0, 0.0, 5) shouldContainExactly listOf(6.0, 4.0, 2.0, 0.0, 0.0)
        speeds(-8.0, 0.0, 5) shouldContainExactly listOf(-6.0, -4.0, -2.0, 0.0, 0.0)
        speeds(1.0, 0.0, 1) shouldContainExactly listOf(0.0)
        speeds(5.0, 4.0, 1) shouldContainExactly listOf(4.0)
        speeds(8.0, 3.0, 4) shouldContainExactly listOf(6.0, 4.0, 3.0, 3.0)
    }

    test("MOVE-001 Positive: a bot that is asked to drive the other way brakes first") {
        speeds(8.0, -8.0, 6) shouldContainExactly listOf(6.0, 4.0, 2.0, 0.0, -1.0, -2.0)
        speeds(-8.0, 8.0, 6) shouldContainExactly listOf(-6.0, -4.0, -2.0, 0.0, 1.0, 2.0)
    }

    test("MOVE-001 Positive: what is left of the turn after braking to 0 speeds the bot up the other way") {
        // Half of the turn is used to brake from 1 to 0
        calcNewBotSpeed(1.0, -8.0) shouldBe (-0.5 plusOrMinus 1e-9)
        calcNewBotSpeed(-1.0, 8.0) shouldBe (0.5 plusOrMinus 1e-9)
        calcNewBotSpeed(1.5, -8.0) shouldBe (-0.25 plusOrMinus 1e-9)
        calcNewBotSpeed(1.0, -0.25) shouldBe (-0.25 plusOrMinus 1e-9)
    }
})
