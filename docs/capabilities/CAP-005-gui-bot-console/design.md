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

The Events tab is a list that draws only the lines on screen, so its cost does not grow with the number of events. `BotEventListModel` holds the events and turns them into lines, and builds the lines with fields only for opened events. It keeps the newest 10,000 events instead of using the setting for the largest number of characters, whose default is about 50 events, so that an opened event is still there while the battle runs. `BotEventList` follows the newest event until the player chooses or opens an event or scrolls up, and again when the player scrolls back to the bottom or presses End. Events arrive on another thread and are collected in a queue that is emptied ten times a second. The tab shares the scroll pane and buttons with the consoles that show ANSI text through `BaseConsolePanel`.

The remaining design lives in the implementation and the architecture corpus (`docs/architecture/`, `docs/decisions/`).
