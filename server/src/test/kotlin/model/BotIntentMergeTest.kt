package model

import dev.robocode.tankroyale.server.model.BotId
import dev.robocode.tankroyale.server.model.BotIntent
import dev.robocode.tankroyale.server.model.TeamMessage
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class BotIntentMergeTest : FunSpec({
    tags(Tag("Unit"))

    fun message(text: String, receiver: Int? = null) = TeamMessage(text, "String", receiver?.let { BotId(it) })

    test("PRO-016: Positive: a later intent's team messages follow the stored ones").config(tags = setOf(Tag("PRO-016"))) {
        val stored = BotIntent(teamMessages = listOf(message("late-a"), message("late-b", 2)))

        stored.mergeLater(BotIntent(targetSpeed = 4.0, teamMessages = listOf(message("next"))))

        stored.teamMessages shouldBe listOf(message("late-a"), message("late-b", 2), message("next"))
        stored.targetSpeed shouldBe 4.0
    }

    test("PRO-016: Negative: an empty or absent list in a later intent removes no stored message").config(tags = setOf(Tag("PRO-016"))) {
        val stored = BotIntent(teamMessages = listOf(message("late")))

        stored.mergeLater(BotIntent(teamMessages = emptyList()))
        stored.mergeLater(BotIntent(teamMessages = null))

        stored.teamMessages shouldBe listOf(message("late"))
    }
})
