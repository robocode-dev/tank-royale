package connection

import com.google.gson.Gson
import com.google.gson.JsonObject
import dev.robocode.tankroyale.schema.BotIntent
import dev.robocode.tankroyale.server.connection.ClientWebSocketsHandler
import dev.robocode.tankroyale.server.connection.IConnectionListener
import dev.robocode.tankroyale.server.core.ServerSetup
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The server handles what one client sends in the order it arrives (PRO-016). */
class ClientMessageOrderTest : FunSpec({
    tags(Tag("Unit"))

    fun handler(listener: IConnectionListener) =
        ClientWebSocketsHandler(ServerSetup(), listener, emptySet(), emptySet(), false, false) { _, _ -> }

    fun join(handler: ClientWebSocketsHandler, listener: IConnectionListener): WebSocket {
        val socket = mockk<WebSocket>(relaxed = true)
        var handshake: String? = null
        every { socket.send(any<String>()) } answers { handshake = firstArg() }
        handler.onOpen(socket, mockk<ClientHandshake>(relaxed = true))
        verify(timeout = 5_000) { socket.send(any<String>()) }
        handler.onMessage(socket, JsonObject().apply {
            addProperty("type", "BotHandshake")
            addProperty("sessionId", Gson().fromJson(requireNotNull(handshake), JsonObject::class.java).get("sessionId").asString)
            addProperty("name", "Bot")
            addProperty("version", "1.0")
            add("authors", Gson().toJsonTree(listOf("test")))
        }.toString())
        verify(timeout = 5_000) { listener.onBotJoined(socket, any()) }
        return socket
    }

    fun intent(number: Int) = """{"type":"BotIntent","turnRate":$number}"""

    test("testPRO016_UnitPositive_handlesTheIntentsOfABotInTheOrderTheyArrive")
        .config(tags = setOf(Tag("PRO-016"))) {
        val listener = mockk<IConnectionListener>(relaxed = true)
        handler(listener).use { handler ->
            val socket = join(handler, listener)
            val handled = CopyOnWriteArrayList<Int>()
            val done = CountDownLatch(20)
            every { listener.onBotIntent(any(), any(), any()) } answers {
                val number = thirdArg<BotIntent>().turnRate.toInt()
                if (number % 5 == 0) Thread.sleep(20) // the next ones would overtake it
                handled += number
                done.countDown()
            }

            for (number in 0 until 20) handler.onMessage(socket, intent(number))

            done.await(10, TimeUnit.SECONDS) shouldBe true
            handled.toList() shouldBe (0 until 20).toList()
        }
    }

    test("testPRO016_UnitNegative_aBotDoesNotWaitForTheIntentOfAnother")
        .config(tags = setOf(Tag("PRO-016"))) {
        val listener = mockk<IConnectionListener>(relaxed = true)
        handler(listener).use { handler ->
            val slow = join(handler, listener)
            val fast = join(handler, listener)
            val fastHandled = CountDownLatch(1)
            val slowSawFast = CountDownLatch(1)
            every { listener.onBotIntent(slow, any(), any()) } answers {
                if (fastHandled.await(5, TimeUnit.SECONDS)) slowSawFast.countDown()
            }
            every { listener.onBotIntent(fast, any(), any()) } answers { fastHandled.countDown() }

            handler.onMessage(slow, intent(1))
            handler.onMessage(fast, intent(2))

            slowSawFast.await(10, TimeUnit.SECONDS) shouldBe true
        }
    }

    test("testPRO016_UnitNegative_anIntentThatFailsDoesNotHoldBackTheNextOnes")
        .config(tags = setOf(Tag("PRO-016"))) {
        val listener = mockk<IConnectionListener>(relaxed = true)
        val handled = CopyOnWriteArrayList<Int>()
        handler(listener).use { handler ->
            val socket = join(handler, listener)
            every { listener.onBotIntent(any(), any(), any()) } answers {
                Thread.sleep(5)
                val number = thirdArg<BotIntent>().turnRate.toInt()
                check(number != 0) { "cannot handle this one" }
                handled += number
            }
            for (number in 0 until 20) handler.onMessage(socket, intent(number))
        } // closing waits for what is queued
        handled.toList() shouldBe (1 until 20).toList()
    }
})
