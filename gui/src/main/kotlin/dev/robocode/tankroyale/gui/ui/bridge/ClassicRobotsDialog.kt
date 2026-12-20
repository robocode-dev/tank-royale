package dev.robocode.tankroyale.gui.ui.bridge

import dev.robocode.tankroyale.common.util.Version
import dev.robocode.tankroyale.gui.bridge.BridgeDocument
import dev.robocode.tankroyale.gui.bridge.BridgeFetch
import dev.robocode.tankroyale.gui.bridge.BridgeImport
import dev.robocode.tankroyale.gui.bridge.BridgeJar
import dev.robocode.tankroyale.gui.bridge.BridgeJava
import dev.robocode.tankroyale.gui.bridge.BridgePlan
import dev.robocode.tankroyale.gui.bridge.BridgeProblemForm
import dev.robocode.tankroyale.gui.bridge.BridgeProgram
import dev.robocode.tankroyale.gui.bridge.BridgeStatus
import dev.robocode.tankroyale.gui.bridge.ClassicRobotsImport
import dev.robocode.tankroyale.gui.bridge.ProcessBridgeRunner
import dev.robocode.tankroyale.gui.bridge.RunnerVersionAsking
import dev.robocode.tankroyale.gui.settings.ConfigSettings
import dev.robocode.tankroyale.gui.ui.MainFrame
import dev.robocode.tankroyale.gui.ui.Messages
import dev.robocode.tankroyale.gui.ui.components.RcDialog
import dev.robocode.tankroyale.gui.util.Browser
import dev.robocode.tankroyale.common.util.UserDataDirectory
import dev.robocode.tankroyale.rumble.GitHubAddresses
import dev.robocode.tankroyale.rumble.HttpGitHubApi
import dev.robocode.tankroyale.rumble.HttpProgramDownload
import net.miginfocom.swing.MigLayout
import java.awt.BorderLayout
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Executors
import javax.swing.JButton
import javax.swing.JFileChooser
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTable
import javax.swing.JTextArea
import javax.swing.JTextField
import javax.swing.ListSelectionModel
import javax.swing.SwingUtilities
import javax.swing.table.DefaultTableModel

/**
 * The Classic Robocode robots screen: fetches the Robocode API bridge when the person asks, imports a folder of
 * Classic robot jars or a Classic Robocode installation through it into the program's own bot root, adds that bot root
 * to the bot root directories, and opens the bridge's problem form prefilled. The work runs off the event thread;
 * what decides each step is in the `gui.bridge` package.
 */
class ClassicRobotsDialog private constructor() : RcDialog(MainFrame, "classic_robots_dialog") {

    private val userData: Path = UserDataDirectory.get().toPath()
    private val background = Executors.newSingleThreadExecutor { Thread(it, "classic-robots").apply { isDaemon = true } }
    private val program = newProgram(userData)

    private val statusLabel = JLabel(text("bridge.status.looking"))
    private val installButton = JButton(text("bridge.button.install"))
    private val sourceField = JTextField(lastSource ?: "", 40)
    private val browseButton = JButton(text("bridge.button.browse"))
    private val importButton = JButton(text("bridge.button.import"))
    private val reportButton = JButton(text("bridge.button.report"))
    private val message = wrapped("")
    private val results = object : DefaultTableModel(arrayOf(text("bridge.column.jar"), text("bridge.column.result"), text("bridge.column.details")), 0) {
        override fun isCellEditable(row: Int, column: Int) = false
    }
    private val table = JTable(results).apply { selectionModel.selectionMode = ListSelectionModel.SINGLE_SELECTION }

    private var status: BridgeStatus? = null
    private var lastImport: BridgeImport? = null

    init {
        val content = JPanel(MigLayout("insets 12, wrap 3, fillx", "[][grow, fill][]", "[][][][grow, fill][]")).apply {
            add(wrapped(text("bridge.intro")), "span 3, growx, wmin 10")
            add(statusLabel, "span 2, growx")
            add(installButton, "growx")
            add(JLabel(text("bridge.label.source")))
            add(sourceField, "growx")
            add(browseButton, "growx")
            add(JScrollPane(table), "span 3, grow, hmin 160")
            add(message, "span 2, growx, wmin 10")
            add(JPanel(MigLayout("insets 0", "[][]")).apply {
                add(reportButton)
                add(importButton)
            }, "right")
        }
        contentPane.add(content, BorderLayout.CENTER)
        installButton.addActionListener { install() }
        browseButton.addActionListener { browse() }
        importButton.addActionListener { import() }
        reportButton.addActionListener { report() }
        setSize(760, 480)
        setLocationRelativeTo(owner)
        refreshStatus()
    }

    private fun refreshStatus() {
        busy(true)
        work {
            val looked = program.look()
            later {
                status = looked
                statusLabel.text = when (looked) {
                    is BridgeStatus.Ready -> text("bridge.status.ready", looked.version.version)
                    is BridgeStatus.Missing -> text("bridge.status.missing")
                    is BridgeStatus.Unusable -> text("bridge.status.unusable")
                }
                installButton.text = text(if (looked is BridgeStatus.Missing) "bridge.button.install" else "bridge.button.update")
                busy(false)
            }
        }
    }

    private fun install() {
        busy(true)
        show(text("bridge.status.checking"))
        work {
            val plan = program.plan()
            later {
                when (plan) {
                    is BridgePlan.Current -> { show(text("bridge.message.current", plan.status.version.version)); busy(false) }
                    is BridgePlan.Unavailable -> { show(plan.reason.message); busy(false) }
                    is BridgePlan.Needed -> confirmAndFetch(plan)
                }
            }
        }
    }

    private fun confirmAndFetch(plan: BridgePlan.Needed) {
        val megabytes = "%.1f".format(plan.candidates.maxOf { it.size } / (1024.0 * 1024.0))
        val answer = JOptionPane.showConfirmDialog(this, text("bridge.confirm.fetch", plan.newest.version, megabytes), title, JOptionPane.OK_CANCEL_OPTION)
        if (answer != JOptionPane.OK_OPTION) { show(""); busy(false); return }
        show(text("bridge.status.fetching", plan.newest.version))
        val botRoot = ClassicRobotsImport.botRoot(userData)
        work {
            val fetched = program.fetch(plan)
            // An updated bridge brings its runtime library; importing the bot root again puts it in place for every bot.
            val refreshed = (fetched as? BridgeFetch.Fetched)?.takeIf { ClassicRobotsImport.imported(botRoot) }
                ?.let { ProcessBridgeRunner(it.status.jar).run(ClassicRobotsImport.refreshArguments(botRoot)) }
            later {
                when (fetched) {
                    is BridgeFetch.Fetched -> show(text("bridge.message.fetched", fetched.status.version.version))
                    is BridgeFetch.Failed -> show(fetched.reason.message)
                }
                if (refreshed != null) shown(refreshed, text("bridge.message.fetched", (fetched as BridgeFetch.Fetched).status.version.version) + " ")
                refreshStatus()
            }
        }
    }

    private fun browse() {
        val chooser = JFileChooser(sourceField.text.ifBlank { null }).apply {
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            dialogTitle = text("bridge.label.source")
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) sourceField.text = chooser.selectedFile.path
    }

    private fun import() {
        val ready = status as? BridgeStatus.Ready ?: run { show(text("bridge.message.install_first")); return }
        val source = sourceField.text.trim()
        val sourcePath = runCatching { Path.of(source) }.getOrNull()
        if (source.isEmpty() || sourcePath == null || !Files.isDirectory(sourcePath)) { show(text("bridge.message.choose_source")); return }
        lastSource = source
        busy(true)
        results.rowCount = 0
        show(text("bridge.status.importing"))
        val botRoot = ClassicRobotsImport.botRoot(userData)
        work {
            val result = ProcessBridgeRunner(ready.jar).run(ClassicRobotsImport.arguments(sourcePath, botRoot))
            later {
                shown(result, "")
                busy(false)
            }
        }
    }

    /** Shows what an import gave, after [prefix]. */
    private fun shown(result: dev.robocode.tankroyale.gui.bridge.BridgeRunResult, prefix: String) {
        when (val document = result.document) {
            is BridgeDocument.Import -> { imported(document.value); show(prefix + message.text) }
            is BridgeDocument.Error -> show(prefix + text(ClassicRobotsImport.messageKey(document.value.code), document.value.message))
            else -> show(prefix + text("bridge.error.failed", text("bridge.message.no_document", result.exitCode)))
        }
    }

    private fun imported(import: BridgeImport) {
        results.rowCount = 0
        lastImport = import
        for (jar in import.jars) {
            val name = jar.path.substringAfterLast('/').substringAfterLast('\\')
            results.addRow(arrayOf(name, text("bridge.result.${jar.status}"), jar.error ?: jar.bots.joinToString(", ")))
        }
        val folders = ClassicRobotsImport.withBotRoot(ConfigSettings.botFolders, import.botRoot)
        // Labels mark special folders, such as the Rumble's downloads, so the bridge's bot root keeps none.
        ConfigSettings.saveBotFolders(folders, ConfigSettings.botDirectoryLabels)
        val failed = import.jars.count { it.status == "failed" }
        show(if (failed == 0) text("bridge.message.imported", import.jars.size) else text("bridge.message.imported_with_failures", import.jars.size - failed, failed))
    }

    private fun report() {
        val selected = table.selectedRow.takeIf { it >= 0 }?.let { row -> lastImport?.jars?.getOrNull(row) }
        val bridgeVersion = (status as? BridgeStatus.Ready)?.version?.version
        busy(true)
        work {
            val javaVersion = bridgeJavaVersion()
            val address = BridgeProblemForm.address(
                bridgeVersion, Version.version, javaVersion,
                "${System.getProperty("os.name")} ${System.getProperty("os.version")}",
                selected, lastImport?.let { BridgeProblemForm.summary(it) } ?: "",
            )
            later { Browser.browse(address); busy(false) }
        }
    }


    private fun busy(working: Boolean) {
        listOf(installButton, browseButton, importButton, reportButton).forEach { it.isEnabled = !working }
    }

    private fun show(text: String) {
        message.text = text
    }

    private fun later(action: () -> Unit) = SwingUtilities.invokeLater(action)

    /** Runs [task] off the event thread; an unexpected failure is shown and leaves the screen usable. */
    private fun work(task: () -> Unit) = background.execute {
        try {
            task()
        } catch (e: Exception) {
            later { show(text("bridge.error.failed", e.message ?: e.javaClass.simpleName)); busy(false) }
        }
    }

    private fun wrapped(value: String) = JTextArea(value).apply {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        isOpaque = false
        border = null
    }

    private fun text(key: String, vararg arguments: Any): String = String.format(Messages.get(key), *arguments)

    companion object {
        /** The source the person imported last in this run of the program. */
        private var lastSource: String? = null

        /** Opens the screen. */
        fun open() {
            ClassicRobotsDialog().isVisible = true
        }

        /** Opens the screen and checks GitHub for a newer bridge that runs with this Tank Royale. */
        fun openAndCheckForUpdate() {
            ClassicRobotsDialog().apply {
                isVisible = true
                install()
            }
        }

        /** Opens the bridge's problem form prefilled with the versions, for no robot in particular. */
        fun reportProblem() {
            Thread({
                val bridgeVersion = (newProgram(UserDataDirectory.get().toPath()).look() as? BridgeStatus.Ready)?.version?.version
                val address = BridgeProblemForm.address(
                    bridgeVersion, Version.version, bridgeJavaVersion(),
                    "${System.getProperty("os.name")} ${System.getProperty("os.version")}", null, "",
                )
                SwingUtilities.invokeLater { Browser.browse(address) }
            }, "classic-robots-report").apply { isDaemon = true }.start()
        }

        /** The bridge's own guide, for using it without this screen and for what is not yet as in Classic Robocode. */
        const val GUIDE = "https://github.com/robocode-dev/robocode-api-bridge/blob/main/guide/README.md"

        private fun newProgram(userData: Path) = BridgeProgram(
            userData, Version.version, HttpGitHubApi(addresses = GitHubAddresses.PUBLIC), HttpProgramDownload(releases = BridgeProgram.RELEASES),
            RunnerVersionAsking { ProcessBridgeRunner(it) },
        )

        /** The first line of `java -version` for the Java the bridge runs with, or "unknown". */
        private fun bridgeJavaVersion(): String = try {
            val process = ProcessBuilder(BridgeJava.executable(), "-version").redirectErrorStream(true).start()
            process.outputStream.close()
            val first = process.inputStream.bufferedReader().readLine()
            process.waitFor()
            first?.trim() ?: "unknown"
        } catch (e: Exception) {
            "unknown"
        }
    }
}
