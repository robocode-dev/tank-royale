# The GUI

The **GUI** is the main desktop interface for Robocode Tank Royale. It helps you:

- connect to local or remote servers
- select bots and configure battles
- watch battles live and inspect bot state
- play ranked in the Tank Royale Rumble: submit bots, download bots and contribute battles
- record battles and replay them later
- configure GUI, server, debug, and sound settings

Use this page as the entry point for the GUI documentation:

- [Setting up and starting a battle](gui-battle-setup.md)
- [Viewing battles and bot state](gui-battle-view.md)
- [Recording and replaying battles](gui-recording-and-replay.md)
- [Classic Robocode robots](gui-classic-robots.md)
- [Configuring the GUI](gui-configuration.md)
- [The Rumble in the GUI](../rumble/gui.md)

## Start window

When launching the GUI, you are greeted by the start window:

<ThemeImage
  dark-src="/images/gui/dark/start-window.png"
  light-src="/images/gui/light/start-window.png"
  alt="Start window"
/>

The menu bar at the top provides quick access to the main tasks, such as starting a new battle with `Ctrl+B`.

## Classic

Use **Classic > Import Robots...** to bring Classic Robocode robots into Tank Royale with the Robocode API Bridge. **Check for Bridge Update...** checks for a newer compatible bridge, and **Bridge Guide** opens the bridge documentation. Use **Classic > Feedback** to report a bridge problem or suggest a feature. See [Classic Robocode robots](gui-classic-robots.md) for the Java requirements and import steps.

## Rumble

The **Rumble** menu is your way into the ranked competition. Sign in, submit your bot, download other bots to practise against, run ranked battles and follow your results. See [the Rumble in the GUI](../rumble/gui.md).

<ThemeImage
  dark-src="/images/gui/dark/rumble-menu.png"
  light-src="/images/gui/light/rumble-menu.png"
  alt="The Rumble menu"
/>

## Starting a battle

For battle setup, bot selection, booting local bots, and rule configuration, see
[Setting up and starting a battle](gui-battle-setup.md).

## Viewing the battle

For the live arena view, battle controls, and bot inspection tools, see
[Viewing battles and bot state](gui-battle-view.md).

## Recording

For auto-recording and replaying recorded battles, see
[Recording and replaying battles](gui-recording-and-replay.md#recording-battles).

## Replaying

For replay controls and replay file handling, see
[Recording and replaying battles](gui-recording-and-replay.md#replaying-battles).

## Setup Rules

For the game type selector and rule configuration dialog, see
[Setting up and starting a battle](gui-battle-setup.md#setup-rules).

## Local Server Log

For the local server log viewer and related server dialogs, see
[Configuring the GUI](gui-configuration.md#local-server-log).

## GUI Options

For language, UI scaling, console limits, and tank color mode, see
[Configuring the GUI](gui-configuration.md#gui-options).

## Server Options

For local server settings, secrets, and remote server connections, see
[Configuring the GUI](gui-configuration.md#server-options).

## Debug Options

For development and testing features such as initial bot position, see
[Configuring the GUI](gui-configuration.md#debug-options).

## Sound Options

For audio settings and sound effect controls, see
[Configuring the GUI](gui-configuration.md#sound-options).

## About box

For version, runtime, and support information shown in the About dialog, see
[Configuring the GUI](gui-configuration.md#about-box).

## Help and feedback

The **Help** menu opens these pages. **Help > Feedback** has **Report a Problem...**, **Suggest a New Feature...** and **Web View Feedback...**, which open the matching form on GitHub. The last one is about [watching battles in the browser](gui-battle-view.md#watching-in-the-browser).
