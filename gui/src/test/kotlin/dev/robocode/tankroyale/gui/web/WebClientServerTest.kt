package dev.robocode.tankroyale.gui.web

import dev.robocode.tankroyale.gui.player.ReplayPosition
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.File
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds

class WebClientServerTest : FunSpec({

    val address = ServerAddress("ws://localhost:7654", "the-secret")
    val changes = CopyOnWriteArrayList<Boolean>()
    lateinit var server: WebClientServer

    beforeTest {
        changes.clear()
        server = WebClientServer(address, { ReplayPosition(12, true) }) { changes += server.isPageShowing }
    }
    afterTest { server.close() }

    fun origin() = server.pageUrl("en", true, 50).substringBefore("/?")

    fun raw(request: String): String = Socket("127.0.0.1", URI(origin()).port).use {
        it.getOutputStream().write(request.replace("\n", "\r\n").toByteArray())
        it.getInputStream().bufferedReader().readLine().orEmpty()
    }

    context("WEB-001").config(tags = setOf(Tag("WEB-001"))) {
        test("WEB-001: Positive: a page gets the address and secret of the server") {
            TestPage(server.pageUrl("en", true, 50)).use {
                it.server shouldBe mapOf("url" to "ws://localhost:7654", "secret" to "the-secret")
            }
        }
        test("WEB-001: Positive: a page is told when the Swing client begins to use another server") {
            TestPage(server.pageUrl("en", true, 50)).use {
                server.useServer(ServerAddress("ws://example.org:7654", ""))
                it.next().toString() shouldBe """{"type":"server","server":{"url":"ws://example.org:7654"}}"""
            }
        }
        test("WEB-001: Negative: a page is not told when the server is the same") {
            TestPage(server.pageUrl("en", true, 50)).use {
                server.useServer(address)
                it.next(300) shouldBe null
            }
        }
    }

    context("WEB-005").config(tags = setOf(Tag("WEB-005"))) {
        test("WEB-005: Positive: the Swing client hears when a page begins to show the battle and when it is closed") {
            TestPage(server.pageUrl("en", true, 50)).use {
                changes.shouldContainExactly()
                it.show() shouldBe 204
                changes.shouldContainExactly(true)
            }
            eventually(5.seconds) { changes.shouldContainExactly(true, false) }
        }
    }

    test("SND-003: Positive: the page gets the six sounds of the repository, and there are no others")
        .config(tags = setOf(Tag("SND-003"))) {
            val sounds = File("../sounds").listFiles { file -> file.extension == "wav" }!!
            sounds.map { it.name } shouldContainExactlyInAnyOrder listOf(
                "gunshot.wav", "bullet_hit.wav", "bullets_collision.wav", "wall_collision.wav", "bots_collision.wav", "death.wav",
            )
            sounds.forEach {
                val answer = TestPage.open("${origin()}/sounds/${it.name}")
                answer.contentType shouldBe "audio/wav"
                answer.inputStream.readBytes().contentEquals(it.readBytes()) shouldBe true
            }
        }

    test("SND-004: Positive: the address of the page has the sound and the volume")
        .config(tags = setOf(Tag("SND-004"))) {
            server.pageUrl("en", true, 50) shouldContain "&sound=on&volume=50&"
            server.pageUrl("en", false, 0) shouldContain "&sound=off&volume=0&"
        }

    context("WEB-006").config(tags = setOf(Tag("WEB-006"))) {
        test("WEB-006: Negative: a request without the right key gets nothing") {
            for (key in listOf(null, "", "wrong")) {
                TestPage.open("${origin()}/session", key = key).responseCode shouldBe 403
                TestPage.open("${origin()}/show?page=1", "POST", key).responseCode shouldBe 403
                TestPage.open("${origin()}/recording?number=1", key = key).responseCode shouldBe 403
                TestPage.open("${origin()}/reached?page=1&recording=1&turn=1", "POST", key).responseCode shouldBe 403
            }
            changes.shouldContainExactly()
        }
        test("WEB-006: Negative: a foreign name for this computer gets nothing, even with the key") {
            val key = server.pageUrl("en", true, 50).substringAfter("#")
            raw("GET /session HTTP/1.1\nHost: evil.example\nAuthorization: Bearer $key\n\n") shouldContain "403"
            raw("GET / HTTP/1.1\nHost: evil.example\n\n") shouldContain "403"
        }
        test("WEB-006: Negative: another web page is not allowed to read an answer") {
            val answer = TestPage.open("${origin()}/session").apply { setRequestProperty("Origin", "http://evil.example") }
            answer.responseCode shouldBe 403
            answer.headerFields.keys.none { it?.startsWith("Access-Control", ignoreCase = true) == true } shouldBe true
        }
        test("WEB-006: Negative: another computer cannot connect") {
            val port = URI(origin()).port
            val others = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp }
                .flatMap { it.inetAddresses.toList() }.filter { !it.isLoopbackAddress && it is java.net.Inet4Address }
            others.forEach { other: InetAddress -> runCatching { Socket(other, port).close() }.isFailure shouldBe true }
        }
        test("WEB-006: Negative: only the files of the web client are served") {
            for (path in listOf("/../version.properties", "/%2e%2e/version.properties", "//version.properties", "/missing.js", "/fonts/")) {
                raw("GET $path HTTP/1.1\nHost: ${origin().substringAfter("//")}\n\n") shouldContain "404"
            }
        }
        test("WEB-006: Positive: every key is new, and the secret is not in the address of the page") {
            WebClientServer(address) {}.use { other ->
                val keys = listOf(server, other).map { it.pageUrl("en", true, 50).substringAfter("#") }
                keys.toSet().size shouldBe 2
                keys.all { it.length >= 43 } shouldBe true
            }
            server.pageUrl("en", true, 50) shouldNotContain "the-secret"
        }
    }

    context("WEB-007").config(tags = setOf(Tag("WEB-007"))) {
        test("WEB-007: Positive: the page rests when the Swing client takes the battle back, and can take it again") {
            TestPage(server.pageUrl("en", true, 50)).use {
                it.show()
                server.stopShowing()
                it.nextType() shouldBe "rest"
            }
            TestPage(server.pageUrl("en", true, 50)).use {
                it.show()
                changes.shouldContainExactly(true, false, true)
            }
        }
        test("WEB-007: Positive: a new page takes the battle from the old one") {
            TestPage(server.pageUrl("en", true, 50)).use { old ->
                old.show()
                TestPage(server.pageUrl("en", true, 50)).use { new ->
                    old.next(300) shouldBe null // the old one shows the battle until the new one is ready
                    new.show()
                    old.nextType() shouldBe "rest"
                    changes.shouldContainExactly(true) // the Swing client has nothing to do
                }
            }
        }
        test("WEB-007: Negative: a page that rests cannot take the battle without connecting again") {
            TestPage(server.pageUrl("en", true, 50)).use {
                it.show()
                server.stopShowing()
                it.show() shouldBe 404
                changes.shouldContainExactly(true, false)
            }
        }
    }

    context("WEB-015").config(tags = setOf(Tag("WEB-015"))) {
        val file = Files.createTempFile("recording", ".battle").toFile().apply { writeText("the content"); deleteOnExit() }

        test("WEB-015: Positive: a page gets the recording, the place to go on from, and gives its own place back") {
            server.useRecording(file)
            TestPage(server.pageUrl("en", true, 50)).use {
                val number = it.numberIn(it.hello)
                it.contentOf(number) shouldBe "the content"
                it.take(number) shouldBe """{"turn":12,"paused":true}"""
                changes.shouldContainExactly(true)
                it.tellReached(number, 34, false) shouldBe 204
            }
            eventually(5.seconds) { changes.shouldContainExactly(true, false) }
            server.takeReached() shouldBe ReplayPosition(34, false)
            server.takeReached() shouldBe null
        }
        test("WEB-015: Positive: a page is told when another recording is played, and when none is") {
            TestPage(server.pageUrl("en", true, 50)).use {
                it.numberIn(it.hello) shouldBe null
                server.useRecording(file)
                val first = it.numberIn(it.next())
                server.useRecording(file)
                (it.numberIn(it.next()) != first) shouldBe true
                it.contentOf(first) shouldBe null
                server.useRecording(null)
                it.next().toString() shouldBe """{"type":"recording"}"""
            }
        }
        test("WEB-015: Negative: a page with something else than what the Swing client shows does not take over") {
            TestPage(server.pageUrl("en", true, 50)).use {
                server.useRecording(file)
                val number = it.numberIn(it.next())!!
                it.show() shouldBe 404
                it.take(number + 1) shouldBe null
                changes.shouldContainExactly()
            }
        }
        test("WEB-015: Negative: only the page that plays the recording can say how far it has come") {
            server.useRecording(file)
            TestPage(server.pageUrl("en", true, 50)).use { showing ->
                val number = showing.numberIn(showing.hello)
                showing.tellReached(number, 5, false) shouldBe 404
                showing.take(number)
                TestPage(server.pageUrl("en", true, 50)).use { it.tellReached(number, 6, false) shouldBe 404 }
                showing.tellReached(number!! + 1, 7, false) shouldBe 404
                server.reached shouldBe null
            }
        }
        test("WEB-015: Negative: a recording that has been removed is not served") {
            server.useRecording(file.resolveSibling("missing.battle"))
            TestPage(server.pageUrl("en", true, 50)).use { it.contentOf(it.numberIn(it.hello)) shouldBe null }
        }
    }
})
