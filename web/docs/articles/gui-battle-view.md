# Viewing battles and bot state

This guide covers the GUI features you use after a battle has started:

- watching the live arena
- watching the battle in 3D in your browser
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

## Watching in the browser

Choose **Battle > Open in Browser (experimental)** to watch the live battle in 3D in your web browser:

<ThemeImage
  dark-src="/images/gui/dark/battle-in-browser.png"
  light-src="/images/gui/light/battle-in-browser.png"
  alt="Battle shown in the browser"
/>

If the GUI cannot open a browser on your system, it shows the address instead. Copy it and open it in your browser.

You can see the battle from above, from the side or from behind a bot. Drag to turn the view, scroll to come closer, and
click on a bot to choose it. **Show** turns names, radar and shadows on and off. The page turns shadows off by itself if
your computer cannot keep up.

The battle is shown in one place at a time. While the browser shows it, the GUI neither draws the battle nor plays its
sounds. Everything else in the GUI works as usual, so you still start, pause and stop battles there. Click on
**Show the battle here** in the GUI, or close the page, to get the battle back.

::: tip No sound?
Browsers play no sound until you have clicked somewhere on the page. Click on **Click for sound** above the battle, or anywhere else.
If the page does not ask for a click, the sound is turned off. The page starts with the [sound and volume](installing-sounds.md) you have set in the GUI, and you can change them on the page.
:::

### The console of a bot

Click on the button to the right of a bot in the standing to open its console beside the battle:

<ThemeImage
  dark-src="/images/gui/dark/browser-console.png"
  light-src="/images/gui/light/browser-console.png"
  alt="Bot consoles beside the battle in the browser"
/>

The console shows what the bot writes to its standard output and its error output, with the turn number to the left. You
can have three consoles open at once. The newest text is kept in view until you scroll up to read. Scroll back to the
end, or click on the text and press **End**, to follow it again.

The **Events** tab has one line for each event that concerns the bot. Click on a line to see all the fields of the event,
and click on it again to close it. The buttons above the list decide which kinds of events you see. The event that comes
every turn is hidden until you click on **Every turn**.

<ThemeImage
  dark-src="/images/gui/dark/browser-console-events.png"
  light-src="/images/gui/light/browser-console-events.png"
  alt="The events and the properties of two bots beside the battle in the browser"
/>

The **Properties** tab shows the energy, position, speed and other values of the bot in the turn you see. When the bot has
been destroyed, its last values stay there.

The page only has what has happened since it last connected to the battle. It starts over when you come back to it from
the GUI or a recording, or when the connection has been lost. Open the bot console in the GUI to see earlier text and
events.

The page can also [play recorded battles](gui-recording-and-replay.md#replaying-in-the-browser). It cannot show
debug graphics yet. Use the GUI for those.

### What experimental means

This way of watching battles is new, and we want to know what you think of it before we decide how to go on. The page can
change or be removed in a later release. It only shows battles, so your bots, scores and recordings are the same whether
you watch in the browser or in the GUI.

We have tried it in Chrome and Firefox on Windows and on Ubuntu running under Windows, and in Edge on Windows. We have
not tried it on macOS yet.

### Give feedback

Tell us where you prefer to watch battles, and what you miss or what did not work. Click on **Give feedback** on the page,
or choose **Help > Feedback > Web View Feedback...** in the GUI. Both open the same form on GitHub, and it takes a minute
or two to fill in.

The form is public, and you need a GitHub account to send it. The link fills in your version of Tank Royale and nothing
else. Tank Royale does not count or send anything by itself.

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
