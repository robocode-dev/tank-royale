---
id: CAP-005-design
type: design
status: draft
links: [CAP-005]
title: Design notes for CAP-005 (gui-bot-console)
provenance: inferred
reversal-cost: low
---

# CAP-005 design

The console shows a bot's output, its properties and its events. Which events a bot sees, what they are called from its side, which fields they have, what the one line about an event says, which properties are shown and the ANSI colours are described in one file, [`bot-console.json`](../../../lib/look/src/main/resources/bot-console.json), because the web client shows the same things and the rules must not be kept twice. The file is part of each client: it is packed when the client is built and read once, and nothing is written to it during a battle.

In the Swing client `BotConsoleRules` reads the file and turns a turn into plain data: events with their fields, and property values. It finds a value by the field's name in the message, so a new field of an existing event needs only a line in the file. `BotEventsPanel` and `BotPropertiesPanel` show the data as a list and as a table, and `PaletteAnsiColors` gives the two colour palettes. The web client's reader is [`console.js`](../../../web-ui/sketch/console.js).

The Console and Events tabs, the server log and the booter error log are lists that draw only the lines on screen, so their cost does not grow with the amount of text or the number of events. What they share is in three classes. `LineListModel` holds the entries, turns them into lines and drops the oldest when there is no more room. `LineList` draws the lines and follows the newest line until the player starts reading, and again when the player scrolls back to the bottom or presses End. `BaseConsolePanel` has the scroll pane and the buttons, and because text and events arrive on other threads, it collects them in a queue that is emptied ten times a second.

Console text is split into styled lines by `AnsiLineParser`, which continues an unfinished line and its style in the next piece of text. `LogListModel` keeps the newest text up to the setting for the largest number of characters. `LogList` continues a long line on the next row, wraps again only when the width changes, and lets the player mark text with the mouse and copy it. A mark is a line number and a position in that line, so it stays right when lines are added, dropped or wrapped again.

`BotEventListModel` builds the lines with fields only for opened events. It keeps the newest 10,000 events instead of using the setting for the largest number of characters, whose default is about 50 events, so that an opened event is still there while the battle runs. `BotEventList` opens and closes events, and choosing or opening one also counts as reading.

The remaining design lives in the implementation and the architecture corpus (`docs/architecture/`, `docs/decisions/`).
