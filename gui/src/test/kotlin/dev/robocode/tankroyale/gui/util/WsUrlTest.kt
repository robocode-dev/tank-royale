package dev.robocode.tankroyale.gui.util

import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class WsUrlTest : FunSpec({

    test("WEB-023: Positive: an address is completed with the usual port of its scheme")
        .config(tags = setOf(Tag("WEB-023"))) {
            mapOf(
                "localhost" to "ws://localhost:7654",
                "localhost:80" to "ws://localhost:80",
                "ws://server" to "ws://server:7654",
                "ws://server:80" to "ws://server:80",
                "ws://[::1]" to "ws://[::1]:7654",
                "ws://server/path:12" to "ws://server:7654/path:12",
                "wss://example.org" to "wss://example.org:443",
                "wss://example.org/" to "wss://example.org:443",
                " WSS://example.org:8443 " to "wss://example.org:8443",
                "wss://example.org/tankroyale" to "wss://example.org:443/tankroyale",
                "" to "ws://:7654", // what is saved when the last remote server is removed
            ).forEach { (partial, complete) -> WsUrl(partial).origin shouldBe complete }
        }

    test("WEB-023: Negative: only an address of a WebSocket server can be added")
        .config(tags = setOf(Tag("WEB-023"))) {
            listOf("ws://server", "ws://10.0.0.1:7654", "wss://example.org", "wss://example.org:8443/tankroyale", "WSS://example.org")
                .forEach { (it to WsUrl.isValidWsUrl(it)) shouldBe (it to true) }
            listOf("", "server", "ws://", "wss://", "wss:/", "https://example.org", "wss://example.", "wss://a b",
                "wss://example.org:99999", "wss://example.org/#there")
                .forEach { (it to WsUrl.isValidWsUrl(it)) shouldBe (it to false) }
        }
})
