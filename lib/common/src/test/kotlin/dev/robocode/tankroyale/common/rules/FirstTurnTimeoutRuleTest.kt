package dev.robocode.tankroyale.common.rules

import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** The one rule the server, the GUI and the runner use to fill in a first-turn timeout that was not given. */
class FirstTurnTimeoutRuleTest : FunSpec({
    tags(Tag("Unit"))

    test("PRO-018: Positive: an omitted first-turn timeout becomes the default, or the turn timeout when longer")
        .config(tags = setOf(Tag("PRO-018"))) {
            effectiveFirstTurnTimeoutMicros(null, 30_000) shouldBe DEFAULT_FIRST_TURN_TIMEOUT_MICROS
            effectiveFirstTurnTimeoutMicros(null, 500_000) shouldBe 500_000
            effectiveFirstTurnTimeoutMicros(null, 30_000, defaultMicros = 200_000) shouldBe 200_000
        }

    test("PRO-018: Positive: a given first-turn timeout is kept as it is")
        .config(tags = setOf(Tag("PRO-018"))) {
            effectiveFirstTurnTimeoutMicros(700_000, 30_000) shouldBe 700_000
            effectiveFirstTurnTimeoutMicros(30_000, 30_000) shouldBe 30_000
        }
})
