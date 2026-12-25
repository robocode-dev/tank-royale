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

The console shows a bot's output, its properties and its events. Which events a bot sees, what they are called from its side, which fields they have, which properties are shown and the ANSI colours are described in one file, [`bot-console.json`](../../../lib/look/src/main/resources/bot-console.json), because the web client shows the same things and the rules must not be kept twice. The file is part of each client: it is packed when the client is built and read once, and nothing is written to it during a battle.

In the Swing client `BotConsoleRules` reads the file and turns a turn into plain data: events with their fields, and property values. It finds a value by the field's name in the message, so a new field of an existing event needs only a line in the file. `BotEventsPanel` and `BotPropertiesPanel` write the data as text and as a table, and `PaletteAnsiColors` gives the two colour palettes. The web client's reader is [`console.js`](../../../web-ui/sketch/console.js).

The remaining design lives in the implementation and the architecture corpus (`docs/architecture/`, `docs/decisions/`).
