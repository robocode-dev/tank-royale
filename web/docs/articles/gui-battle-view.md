# Viewing battles and bot state

This guide covers the GUI features you use after a battle has started:

- watching the live arena
- controlling playback speed and debug stepping
- reading battle results
- inspecting bot console output, properties, and events

## Viewing the battle

When a battle begins, the GUI switches to the battle arena:

<ThemeImage
  dark-src="/images/gui/dark/battle-view.png"
  light-src="/images/gui/light/battle-view.png"
  alt="Battle View"
/>

## Battle results

When the configured number of rounds has been played, the GUI shows the final ranking for each bot:

<ThemeImage
  dark-src="/images/gui/dark/results.png"
  light-src="/images/gui/light/results.png"
  alt="Battle Results"
/>

See [Scoring](scoring.md) for how ranks and score fields are calculated.

Use the control panel at the bottom to manage the battle:

<ThemeImage
  dark-src="/images/gui/dark/control-panel.png"
  light-src="/images/gui/light/control-panel.png"
  alt="Control Panel"
/>

Controls include:

- pause or resume the battle
- single-step through turns while paused
- stop or restart the battle
- adjust TPS (turns per second) with the slider, input field, or default button
- enable debug mode so each **Next Turn** click executes one complete turn and then pauses

Unlike regular pause, debug mode always lets the current turn finish before pausing.

## Viewing the bot console

The left side panel contains one button for each participating bot:

<ThemeImage
  dark-src="/images/gui/dark/side-panel.png"
  light-src="/images/gui/light/side-panel.png"
  alt="Side Panel"
/>

If a bot is connected with a debugger attached, its button shows a 🐛 indicator:

<ThemeImage
  dark-src="/images/gui/dark/debug-on-bot-button.png"
  light-src="/images/gui/light/debug-on-bot-button.png"
  alt="Bot button with debugger indicator"
/>

This indicates that breakpoint mode has been auto-enabled for that bot. The turn clock will suspend whenever the bot is
late delivering intent, which prevents missed turns while you step through code in an IDE.

Clicking a bot button opens its console window:

<ThemeImage
  dark-src="/images/gui/dark/bot-console.png"
  light-src="/images/gui/light/bot-console.png"
  alt="Bot Console"
/>

The **Console** tab shows stdout and stderr output from the bot. The [booter] redirects these streams when launching
local bots.

Output includes:

- <font color=#00AAAA>Cyan</font> turn labels
- <font color=lightgray>White</font> standard output
- <font color=#FF5733>Red</font> standard error
- <font color=#377B37>Green</font> game info messages

The console scrolls along with the newest text. It stops when you scroll up or mark text with the mouse, so you can read
or copy while the battle runs. New text is still added below.

::: tip Make the console scroll along again
Scroll all the way down to the bottom, or click in the text and press **End**.
:::

To copy a part of the text, mark it with the mouse and press **Ctrl+C** (**Cmd+C** on macOS). **Copy to clipboard**
copies all the text in the console. The console keeps the newest 100,000 characters, which you can change with
**Console max characters** in the GUI options.

The server log scrolls and copies in the same way.

## Viewing the bot properties

The **Properties** tab displays real-time bot state information:

<ThemeImage
  dark-src="/images/gui/dark/bot-properties.png"
  light-src="/images/gui/light/bot-properties.png"
  alt="Bot properties"
/>

When the server supports breakpoint mode, a **Breakpoint Mode** 🐛 toggle appears alongside the debug graphics toggle.
Breakpoint mode suspends the turn clock for that bot whenever it is late delivering intent.

<ThemeImage
  dark-src="/images/gui/dark/bot-properties-breakpoint.png"
  light-src="/images/gui/light/bot-properties-breakpoint.png"
  alt="Breakpoint Mode"
/>

## Viewing the bot events

The **Events** tab lists all bot events for debugging. Each event is one line with the turn number, the name of the event
and its most important values. Click on a line to see all the fields of the event, and click again to close it:

<ThemeImage
  dark-src="/images/gui/dark/bot-events.png"
  light-src="/images/gui/light/bot-events.png"
  alt="Bot events"
/>

You can also use the arrow keys: up and down choose an event, right opens it and left closes it.

The list follows the newest event. It stops when you choose or open an event or scroll up, so you can read while the
battle runs, and starts again when you scroll back to the bottom of the list or press **End**.

**Copy to clipboard** copies the events with all their fields, also those you have not opened. The tab keeps the newest
10,000 events.

Events include the turn number where they were observed. The exact timing can still vary slightly because of system load
or network latency.

[booter]: booter.md
