package dev.robocode.tankroyale.gui.ui.config

import dev.robocode.tankroyale.common.event.Event
import dev.robocode.tankroyale.gui.settings.ServerSettings
import dev.robocode.tankroyale.gui.ui.Hints
import dev.robocode.tankroyale.gui.ui.Messages
import dev.robocode.tankroyale.gui.ui.Strings
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.createButton
import dev.robocode.tankroyale.gui.ui.extensions.JComponentExt.enableAll
import dev.robocode.tankroyale.gui.ui.server.Server
import dev.robocode.tankroyale.gui.util.Clipboard
import dev.robocode.tankroyale.gui.util.MessageDialog
import net.miginfocom.swing.MigLayout
import java.awt.Component
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JPasswordField

/** The secrets of the local server. They are hidden at first, because the dialog can be on a screen others can see. */
internal class LocalSecretsPanel(
    private val copy: (String) -> Unit = Clipboard::set,
    private val confirm: (String, Component) -> Boolean = MessageDialog::showConfirm,
) : JPanel(MigLayout("insets 0, fillx", "[right][grow, fill][][]")) {

    private val rows = listOf(
        SecretRow("bot_secret") { ServerSettings.botSecrets },
        SecretRow("controller_secret") { ServerSettings.controllerSecrets },
    )
    private val renewButton = button("renew") { renew() }.apply {
        name = "server.secrets.renew"
        toolTipText = Hints.get("option.server.renew")
    }

    init {
        rows.forEach { it.addTo(this) }
        add(renewButton, "skip 1, growx 0, wrap")
        update()
    }

    /** Shows the secrets that are in use now. There are none to show for a remote server, or when they are turned off. */
    fun update() {
        val isInUse = !ServerSettings.useRemoteServer && ServerSettings.serverSecretsEnabled
        enableAll(isInUse)
        rows.forEach { it.update(isInUse) }
    }

    private fun renew() {
        if (confirm(Messages.get("renew_secrets_confirmation"), this)) {
            Server.renewLocalSecrets()
            update()
        }
    }

    private fun button(text: String, action: () -> Unit): JButton {
        val onClick = Event<JButton>()
        onClick.on(this) { action() }
        return createButton("option.server.$text", onClick)
    }

    private inner class SecretRow(private val key: String, private val secrets: () -> Set<String>) {
        private val field = JPasswordField(24).apply {
            name = "server.$key"
            isEditable = false
        }
        private val hiddenBy = field.echoChar
        private val showButton = button("show") { show(field.echoChar == hiddenBy) }.apply { name = "server.$key.show" }
        private val copyButton = button("copy") { secrets().firstOrNull()?.let(copy) }.apply { name = "server.$key.copy" }
        private val note = JLabel()

        fun addTo(panel: JPanel) {
            panel.add(JLabel(Strings.get("option.server.$key")))
            panel.add(field)
            panel.add(showButton)
            panel.add(copyButton, "wrap")
            panel.add(note, "skip 1, span 3, wrap")
        }

        fun update(isInUse: Boolean) {
            val all = if (isInUse) secrets() else emptySet()
            field.text = all.firstOrNull() ?: ""
            val use = Strings.get("option.server.$key.use")
            note.text = if (all.size > 1) "$use ${Strings.get("option.server.more_secrets")}" else use
            show(false)
        }

        private fun show(isShown: Boolean) {
            field.echoChar = if (isShown) VISIBLE else hiddenBy
            showButton.text = Strings.get(if (isShown) "option.server.hide" else "option.server.show")
        }
    }

    private companion object {
        /** Makes a password field show its text. */
        const val VISIBLE = '\u0000'
    }
}
