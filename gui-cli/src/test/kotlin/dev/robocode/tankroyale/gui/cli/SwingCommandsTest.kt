package dev.robocode.tankroyale.gui.cli

import javax.swing.JPasswordField
import javax.swing.JComboBox
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JTable
import javax.swing.JTextField
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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

    @Test
    fun inspectRedactsCredentialsInTitlesAndCollectionComponents() {
        val comboValue = "wss://agent:combo-secret@example.test:7654"
        val listValue = "wss://agent:list-secret@example.test:7654"
        val tableValue = "wss://agent:table-secret@example.test:7654"
        val textValue = "text-secret-value"
        val panel = JPanel().apply {
            name = "test-window"
            add(JComboBox(arrayOf(comboValue)).apply { name = "server-url" })
            add(JList(arrayOf(listValue)).apply { name = "server-url-list" })
            add(JTable(arrayOf(arrayOf(tableValue)), arrayOf("url")).apply { name = "server-table" })
            add(JTextField(textValue).apply { name = "remote.password" })
        }

        val snapshot = inspectionJson(panel, "wss://agent:title-secret@example.test:7654", includeNonShowing = true)
        val comboText = snapshot["comboBoxes"]!!.jsonArray.single().jsonObject["items"]!!.jsonArray.single().jsonPrimitive.content
        val listText = snapshot["lists"]!!.jsonArray.single().jsonObject["items"]!!.jsonArray.single().jsonPrimitive.content
        val tableText = snapshot["tables"]!!.jsonArray.single().jsonObject["rows"]!!.jsonArray.single().jsonArray.single().jsonPrimitive.content
        val textComponentText = snapshot["textComponents"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content

        assertEquals("wss://[redacted]@example.test:7654", snapshot["title"]!!.jsonPrimitive.content)
        assertEquals("wss://[redacted]@example.test:7654", comboText)
        assertEquals("wss://[redacted]@example.test:7654", listText)
        assertEquals("wss://[redacted]@example.test:7654", tableText)
        assertEquals("[redacted]", textComponentText)
        listOf(comboValue, listValue, tableValue, textValue, "title-secret").forEach {
            assertFalse(snapshot.toString().contains(it))
        }
    }
}
