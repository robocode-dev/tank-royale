package dev.robocode.tankroyale.gui.cli

import javax.swing.JPasswordField
import javax.swing.JTextField
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test

@Tag("Unit")
class SwingCommandsTest {
    @Test
    fun hidesPasswordAndNamedCredentialText() {
        assertEquals("[redacted]", inspectedText(JPasswordField("password-value")))
        assertEquals(
            "[redacted]",
            inspectedText(JTextField("controller-secret-value").apply { name = "remote.server.controller-secret" }),
        )
        assertEquals("[redacted]", inspectedText(JTextField("device-code-value").apply { name = "rumble.device-code" }))
        assertEquals("wss://[redacted]@example.test:7654", inspectedText("wss://agent:password@example.test:7654"))
        assertEquals(
            "wss://example.test?access_token=[redacted]&mode=read",
            inspectedText("wss://example.test?access_token=token-value&mode=read"),
        )
        assertEquals(
            "wss://example.test?access%5Fkey=[redacted]&mode=read",
            inspectedText("wss://example.test?access%5Fkey=key-value&mode=read"),
        )
        assertEquals(
            "wss://example.test?verification%5Fcode=[redacted]",
            inspectedText("wss://example.test?verification%5Fcode=code-value"),
        )
        assertEquals("[redacted]", inspectedText("api-key-value", "server.credentials"))
        assertEquals("New Battle", inspectedText(JTextField("New Battle").apply { name = "game.type.label" }))
        assertEquals("wss://example.test:7654", inspectedText("wss://example.test:7654"))
    }
}
