package dev.robocode.tankroyale.gui.web

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds

class WebClientServerTest : FunSpec({

    var address = ServerAddress("ws://localhost:7654", "the-secret")
    val changes = CopyOnWriteArrayList<Boolean>()
    lateinit var server: WebClientServer

    beforeTest {
        address = ServerAddress("ws://localhost:7654", "the-secret")
        changes.clear()
        server = WebClientServer({ address }, changes::add)
    }
    afterTest { server.close() }

    fun origin() = server.pageUrl("en").substringBefore("/?")

    fun raw(request: String): String = Socket("127.0.0.1", URI(origin()).port).use {
        it.getOutputStream().write(request.replace("\n", "\r\n").toByteArray())
        it.getInputStream().bufferedReader().readLine().orEmpty()
    }

    context("WEB-001").config(tags = setOf(Tag("WEB-001"))) {
        test("WEB-001: Positive: a page gets the address and secret of the server") {
            TestPage(server.pageUrl("en")).use {
                it.server shouldBe mapOf("url" to "ws://localhost:7654", "secret" to "the-secret")
            }
        }
        test("WEB-001: Positive: a page is told when the Swing client begins to use another server") {
            TestPage(server.pageUrl("en")).use {
                address = ServerAddress("ws://example.org:7654", "")
                server.updateServerAddress()
                it.next().toString() shouldBe """{"type":"server","server":{"url":"ws://example.org:7654"}}"""
            }
        }
        test("WEB-001: Negative: a page is not told when the server is the same") {
            TestPage(server.pageUrl("en")).use {
                server.updateServerAddress()
                it.next(300) shouldBe null
            }
        }
    }

    context("WEB-005").config(tags = setOf(Tag("WEB-005"))) {
        test("WEB-005: Positive: the Swing client hears when a page begins to show the battle and when it is closed") {
            TestPage(server.pageUrl("en")).use {
                changes.shouldContainExactly()
                it.show() shouldBe 204
                changes.shouldContainExactly(true)
            }
            eventually(5.seconds) { changes.shouldContainExactly(true, false) }
        }
    }

    context("WEB-006").config(tags = setOf(Tag("WEB-006"))) {
        test("WEB-006: Negative: a request without the right key gets nothing") {
            for (key in listOf(null, "", "wrong")) {
                TestPage.open("${origin()}/session", key = key).responseCode shouldBe 403
                TestPage.open("${origin()}/show?page=1", "POST", key).responseCode shouldBe 403
            }
            changes.shouldContainExactly()
        }
        test("WEB-006: Negative: a foreign name for this computer gets nothing, even with the key") {
            val key = server.pageUrl("en").substringAfter("#")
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
            WebClientServer({ address }, {}).use { other ->
                val keys = listOf(server, other).map { it.pageUrl("en").substringAfter("#") }
                keys.toSet().size shouldBe 2
                keys.all { it.length >= 43 } shouldBe true
            }
            server.pageUrl("en") shouldNotContain "the-secret"
        }
    }

    context("WEB-007").config(tags = setOf(Tag("WEB-007"))) {
        test("WEB-007: Positive: the page rests when the Swing client takes the battle back, and can take it again") {
            TestPage(server.pageUrl("en")).use {
                it.show()
                server.stopShowing()
                it.nextType() shouldBe "rest"
            }
            TestPage(server.pageUrl("en")).use {
                it.show()
                changes.shouldContainExactly(true, false, true)
            }
        }
        test("WEB-007: Positive: a new page takes the battle from the old one") {
            TestPage(server.pageUrl("en")).use { old ->
                old.show()
                TestPage(server.pageUrl("en")).use { new ->
                    old.next(300) shouldBe null // the old one shows the battle until the new one is ready
                    new.show()
                    old.nextType() shouldBe "rest"
                    changes.shouldContainExactly(true) // the Swing client has nothing to do
                }
            }
        }
        test("WEB-007: Negative: a page that rests cannot take the battle without connecting again") {
            TestPage(server.pageUrl("en")).use {
                it.show()
                server.stopShowing()
                it.show() shouldBe 404
                changes.shouldContainExactly(true, false)
            }
        }
    }
})
