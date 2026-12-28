package dev.robocode.tankroyale.gui.ui.menu

import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onBotDirConfig
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onDebugConfig
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onServerConfig
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onSetupRules
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onClassicGuide
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onClassicImport
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onClassicReport
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onClassicUpdate
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onShowServerLog
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onReplayFromFile
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onOpenInBrowser
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onStartBattle
import dev.robocode.tankroyale.gui.server.ServerProcess
import dev.robocode.tankroyale.gui.ui.MenuTitles
import dev.robocode.tankroyale.gui.ui.extensions.JMenuExt.addNewMenuItem
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onAbout
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onHelp
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRebootServer
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onReportProblem
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onSuggestFeature
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onWebViewFeedback
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleAccount
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleContribute
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleDownload
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleGetStarted
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleHelp
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleReport
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleSuggest
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onClassicSuggest
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleMyBots
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleRankings
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleResults
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onRumbleSubmit
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onSoundConfig
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onGuiConfig
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onStartServer
import dev.robocode.tankroyale.gui.ui.menu.MenuEventTriggers.onStopServer
import dev.robocode.tankroyale.gui.ui.server.ServerEvents
import java.awt.event.KeyEvent
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.KeyStroke

object Menu : JMenuBar() {

    private lateinit var showServerLogMenuItem: JMenuItem
    private lateinit var startServerMenuItem: JMenuItem
    private lateinit var rebootServerMenuItem: JMenuItem
    private lateinit var stopServerMenuItem: JMenuItem

    init {
        MenuEventHandlers // important: triggers the initialization of handlers

        setupBattleMenu()
        setupServerMenu()
        setupConfigMenu()
        setupClassicMenu()
        setupRumbleMenu()
        setupHelpMenu()

        ServerEvents.apply {
            onStarted.on(Menu) { updateServerState() }
            onStopped.on(Menu) { updateServerState() }
        }
    }

    private fun setupBattleMenu() {
        add(JMenu(MenuTitles.get("menu.battle")).apply {
            name = "menu.battle"
            mnemonic = KeyEvent.VK_B

            addNewMenuItem("item.start_battle", onStartBattle).apply {
                name = "item.start_battle"
                mnemonic = KeyEvent.VK_B
                accelerator = ctrlDown(mnemonic)
            }
            addNewMenuItem("item.replay_from_file", onReplayFromFile).apply {
                mnemonic = KeyEvent.VK_F
                accelerator = ctrlDown(KeyEvent.VK_O)
            }
            addNewMenuItem("item.open_in_browser", onOpenInBrowser).apply {
                name = "item.open_in_browser"
                mnemonic = KeyEvent.VK_W
            }
            addSeparator()
            addNewMenuItem("item.setup_rules", onSetupRules).apply {
                mnemonic = KeyEvent.VK_R
                accelerator = ctrlDown(mnemonic)
            }
        })
    }

    private fun setupServerMenu() {
        val serverMenu = JMenu(MenuTitles.get("menu.server")).apply {
            name = "menu.server"
            mnemonic = KeyEvent.VK_S

            startServerMenuItem = addNewMenuItem("item.start_local_server", onStartServer)
            stopServerMenuItem = addNewMenuItem("item.stop_local_server", onStopServer)
            rebootServerMenuItem = addNewMenuItem("item.reboot_local_server", onRebootServer)

            showServerLogMenuItem = addNewMenuItem("item.show_local_server_log", onShowServerLog).apply {
                name = "item.show_server_log"
                mnemonic = KeyEvent.VK_L
                accelerator = ctrlDown(mnemonic)
            }
            addSeparator()

            add(startServerMenuItem).apply {
                mnemonic = KeyEvent.VK_S
                accelerator = ctrlDown(mnemonic)
            }
            add(rebootServerMenuItem).apply {
                mnemonic = KeyEvent.VK_R
            }
            add(stopServerMenuItem).apply {
                mnemonic = KeyEvent.VK_T
            }

            updateServerState()
        }
        add(serverMenu)
    }

    private fun setupConfigMenu() {
        add(JMenu(MenuTitles.get("menu.config")).apply {
            mnemonic = KeyEvent.VK_C

            addNewMenuItem("item.bot_root_dirs_config", onBotDirConfig).apply {
                mnemonic = KeyEvent.VK_D
                accelerator = ctrlDown(mnemonic)
            }

            // Place GUI Options before Server Options
            addNewMenuItem("item.gui_config", onGuiConfig).apply {
                mnemonic = KeyEvent.VK_G
            }

            addNewMenuItem("item.server_config", onServerConfig).apply {
                mnemonic = KeyEvent.VK_C
            }

            addNewMenuItem("item.debug_config", onDebugConfig).apply {
                mnemonic = KeyEvent.VK_E
            }

            addNewMenuItem("item.sound_config", onSoundConfig).apply {
                mnemonic = KeyEvent.VK_S
            }
        })
    }

    /** The Classic menu: robots written for Classic Robocode, brought in through the Robocode API bridge. */
    private fun setupClassicMenu() {
        add(JMenu(MenuTitles.get("menu.classic")).apply {
            mnemonic = KeyEvent.VK_L
            addNewMenuItem("item.classic_import", onClassicImport).apply {
                mnemonic = KeyEvent.VK_I
            }
            addNewMenuItem("item.classic_update", onClassicUpdate).apply {
                mnemonic = KeyEvent.VK_U
            }
            addNewMenuItem("item.classic_guide", onClassicGuide).apply {
                mnemonic = KeyEvent.VK_G
            }
            addSeparator()
            add(feedbackMenu(onClassicReport, onClassicSuggest))
        })
    }

    /**
     * A Feedback submenu like the Help menu's, with Report a Problem... and Suggest a New Feature..., for the area of
     * the menu it is in, so feedback is found in the same place in every menu that has its own form.
     */
    private fun feedbackMenu(onReport: MenuEvent, onSuggest: MenuEvent) = JMenu(MenuTitles.get("menu.feedback")).apply {
        mnemonic = KeyEvent.VK_F
        addNewMenuItem("item.report_problem", onReport).apply {
            mnemonic = KeyEvent.VK_R
        }
        addNewMenuItem("item.suggest_feature", onSuggest).apply {
            mnemonic = KeyEvent.VK_S
        }
    }

    /** The Rumble menu, with every entry of the mockups. */
    private fun setupRumbleMenu() {
        add(JMenu(MenuTitles.get("menu.rumble")).apply {
            name = "menu.rumble"
            mnemonic = KeyEvent.VK_R
            addNewMenuItem("item.rumble_get_started", onRumbleGetStarted).apply {
                mnemonic = KeyEvent.VK_T
            }
            // The order of the mockups, with a line between the groups of who uses them: authors, everyone who tries
            // other bots, contributors, and then rankings, the account and help.
            addSeparator()
            addNewMenuItem("item.rumble_submit", onRumbleSubmit).apply {
                mnemonic = KeyEvent.VK_S
            }
            addNewMenuItem("item.rumble_my_bots", onRumbleMyBots).apply {
                mnemonic = KeyEvent.VK_M
            }
            addSeparator()
            addNewMenuItem("item.rumble_download", onRumbleDownload).apply {
                mnemonic = KeyEvent.VK_D
            }
            addSeparator()
            addNewMenuItem("item.rumble_contribute", onRumbleContribute).apply {
                mnemonic = KeyEvent.VK_C
            }
            addNewMenuItem("item.rumble_results", onRumbleResults).apply {
                mnemonic = KeyEvent.VK_Q
            }
            addSeparator()
            addNewMenuItem("item.rumble_rankings", onRumbleRankings).apply {
                mnemonic = KeyEvent.VK_R
            }
            addNewMenuItem("item.rumble_account", onRumbleAccount).apply {
                mnemonic = KeyEvent.VK_G
            }
            addNewMenuItem("item.rumble_help", onRumbleHelp).apply {
                mnemonic = KeyEvent.VK_H
            }
            addSeparator()
            add(feedbackMenu(onRumbleReport, onRumbleSuggest))
        })
    }

    private fun setupHelpMenu() {
        add(JMenu(MenuTitles.get("menu.help")).apply {
            name = "menu.help"
            mnemonic = KeyEvent.VK_H

            addNewMenuItem("item.help", onHelp).apply {
                mnemonic = KeyEvent.VK_H
            }
            add(JMenu(MenuTitles.get("menu.feedback")).apply {
                mnemonic = KeyEvent.VK_F
                addNewMenuItem("item.report_problem", onReportProblem).apply {
                    mnemonic = KeyEvent.VK_R
                }
                addNewMenuItem("item.suggest_feature", onSuggestFeature).apply {
                    mnemonic = KeyEvent.VK_S
                }
                addNewMenuItem("item.web_view_feedback", onWebViewFeedback).apply {
                    name = "item.web_view_feedback"
                    mnemonic = KeyEvent.VK_W
                }
            })
            addNewMenuItem("item.about", onAbout).apply {
                name = "item.about"
                mnemonic = KeyEvent.VK_A
            }
        })
    }

    private fun updateServerState() {
        val localServerIsRunning = ServerProcess.isRunning()

        showServerLogMenuItem.isEnabled = localServerIsRunning
        startServerMenuItem.isEnabled = !localServerIsRunning
        rebootServerMenuItem.isEnabled = localServerIsRunning
        stopServerMenuItem.isEnabled = localServerIsRunning
    }

    private fun ctrlDown(keyEvent: Int) = KeyStroke.getKeyStroke(keyEvent, KeyEvent.CTRL_DOWN_MASK)
}
